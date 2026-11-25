package net.baishishu.compat;

import net.baishishu.BaishishuMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;

/**
 * 道途附属（daotu）联动适配层 —— 全反射、懒解析、失败即永久降级。
 *
 * 依据（javap 实测 1.8.2）：
 *  - net.guzhenren.daotu.DaotuMainDao.of(Player) → 主道 id（未设为空串）；label(String) → 中文名；
 *    主道 id 与百世书 Schools 的字段 id 完全同名（jiandao/jindao/shuidao/xuedao/…），可直接匹配。
 *  - net.guzhenren.daotu.DaotuRun.trialSnapshot(Player) → DaotuTrial$Snapshot
 *    record 访问器 ready()/milestone()/progress()/target()/type()/completed()。
 *
 * 只读：不写道途的 run / 主道 / 试炼状态，缺失时全部方法返回安全默认值。
 */
public final class DaotuLink {
    /** 一次道途观测快照（只读）。 */
    public record Trial(boolean ready, boolean completed, int milestone, int progress, int target, String type) {
        public static final Trial NONE = new Trial(false, false, 0, 0, 0, "");
    }

    private static Boolean loaded;
    private static volatile boolean disabled;

    private static Method mMainDaoOf;
    private static Method mMainDaoLabel;
    private static Method mSnapshot;

    private static Class<?> snapshotClass;
    private static Method mReady;
    private static Method mCompleted;
    private static Method mMilestone;
    private static Method mProgress;
    private static Method mTarget;
    private static Method mType;

    /** 每 20 tick 刷新的主道缓存（熟练度拦截是热路径，不能每次走反射）。 */
    private static final java.util.Map<java.util.UUID, String> DAO_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private DaotuLink() {
    }

    public static boolean present() {
        if (disabled) {
            return false;
        }
        if (loaded == null) {
            try {
                loaded = net.neoforged.fml.ModList.get().isLoaded("daotu");
            } catch (Throwable t) {
                loaded = Boolean.FALSE;
            }
            if (loaded) {
                resolve();
            }
        }
        return loaded != null && loaded && !disabled;
    }

    private static void resolve() {
        try {
            Class<?> md = Class.forName("net.guzhenren.daotu.DaotuMainDao");
            mMainDaoOf = md.getMethod("of", Player.class);
            mMainDaoLabel = md.getMethod("label", String.class);

            Class<?> run = Class.forName("net.guzhenren.daotu.DaotuRun");
            mSnapshot = run.getMethod("trialSnapshot", Player.class);

            snapshotClass = Class.forName("net.guzhenren.daotu.DaotuTrial$Snapshot");
            mReady = snapshotClass.getMethod("ready");
            mCompleted = snapshotClass.getMethod("completed");
            mMilestone = snapshotClass.getMethod("milestone");
            mProgress = snapshotClass.getMethod("progress");
            mTarget = snapshotClass.getMethod("target");
            mType = snapshotClass.getMethod("type");
        } catch (Throwable t) {
            disabled = true;
            BaishishuMod.LOG.warn("百世书：道途适配不可用（{}），相关联动已关闭。", t.toString());
        }
    }

    public static boolean available() {
        return present() && !disabled && mMainDaoOf != null && mSnapshot != null;
    }

    /** 主道 id（如 jiandao）；未定或不可用返回空串。 */
    public static String mainDao(Player player) {
        if (!available() || player == null) {
            return "";
        }
        try {
            Object id = mMainDaoOf.invoke(null, player);
            return id instanceof String s ? s : "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** 主道中文名；未定或不可用返回空串。 */
    public static String mainDaoLabel(Player player) {
        if (!available() || player == null) {
            return "";
        }
        try {
            String id = mainDao(player);
            if (id.isEmpty()) {
                return "";
            }
            Object label = mMainDaoLabel.invoke(null, id);
            return label instanceof String s ? s : id;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 供热路径读取的主道 id（由 {@link #cache(Player)} 每 20 tick 刷新）。 */
    public static String cachedDao(Player player) {
        if (player == null) {
            return "";
        }
        String v = DAO_CACHE.get(player.getUUID());
        return v == null ? "" : v;
    }

    /** 刷新主道缓存；不可用时写入空串并清空。 */
    public static void cache(Player player) {
        if (player == null) {
            return;
        }
        if (!available()) {
            DAO_CACHE.remove(player.getUUID());
            return;
        }
        String dao = mainDao(player);
        if (dao.isEmpty()) {
            DAO_CACHE.remove(player.getUUID());
        } else {
            DAO_CACHE.put(player.getUUID(), dao);
        }
    }

    public static Trial trial(Player player) {
        if (!available() || player == null) {
            return Trial.NONE;
        }
        try {
            Object snap = mSnapshot.invoke(null, player);
            if (snap == null) {
                return Trial.NONE;
            }
            boolean ready = mReady.invoke(snap) instanceof Boolean b && b;
            boolean completed = mCompleted.invoke(snap) instanceof Boolean b2 && b2;
            int milestone = mMilestone.invoke(snap) instanceof Number n ? n.intValue() : 0;
            int progress = mProgress.invoke(snap) instanceof Number n2 ? n2.intValue() : 0;
            int target = mTarget.invoke(snap) instanceof Number n3 ? n3.intValue() : 0;
            Object type = mType.invoke(snap);
            String typeName = type instanceof String s ? s : "";
            return new Trial(ready, completed, milestone, progress, target, typeName);
        } catch (Throwable t) {
            return Trial.NONE;
        }
    }

    /** 给界面用的一行状态；不可用返回空串。 */
    public static String statusLine(ServerPlayer player) {
        if (!available() || player == null) {
            return "";
        }
        String dao = mainDaoLabel(player);
        Trial tr = trial(player);
        StringBuilder sb = new StringBuilder("道途：");
        sb.append(dao.isEmpty() ? "主道未定" : "主道 " + dao);
        if (tr.completed()) {
            sb.append(" · 试炼已通关");
        } else if (tr.target() > 0) {
            sb.append(" · 试炼 ").append(tr.progress()).append("/").append(tr.target());
        }
        return sb.toString();
    }
}
