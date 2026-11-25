package net.baishishu.compat;

import net.baishishu.BaishishuMod;
import net.baishishu.data.PlayerScroll;
import net.minecraft.server.level.ServerPlayer;

/**
 * 天命（tianfu）可选联动适配层 —— 全反射、懒解析、可关闭。
 *
 * 依据：_analysis/reports/tianfu_compat.md（1.4.13/1.4.14/1.4.15 javap 已核对签名）
 *  - 天赋点：玩家 PD 的 tianfu 根下 points(int)；
 *  - 写入口：TianfuData.addPoints(Player,int)（叠加，不覆盖；无溢出守卫，必须自己 clamp）；
 *  - 世数：TianfuData.generation(Player)（根级 tianfu_generation）；
 *  - 「本世初始化 + 难度赠点已完成」的充要观测点：TianfuData.difficulty(Player) != -1；
 *  - 凭据：TianfuData.putLong(Player,"bs_grant_gen",G) 写进 tianfu 根（转世 wipeAll 自动清零，
 *    死亡 Clone 自动复制 ⇒ 天然防死亡重复发放）；
 *  - 写点后必须 TianfuNet.sendAll(ServerPlayer) 刷新客户端快照，否则天命界面按钮置灰。
 * 天命缺失或反射漂移时：disabled=true，永不抛出到游戏主流程。
 */
public final class TianfuLink {
    public static final String QIANCHEN = "tianfu_root_qianchen";
    public static final String SUHUI = "tianfu_root_suhui";
    private static final String MARKER = "bs_grant_gen";

    /** 0=不可用；1=等待发放；2=已发放。 */
    public static final int UNAVAILABLE = 0;
    public static final int PENDING = 1;
    public static final int GRANTED = 2;

    private static Boolean loaded;
    private static volatile boolean disabled;
    private static Class<?> dataClass;
    private static java.lang.reflect.Method mPoints;
    private static java.lang.reflect.Method mAddPoints;
    private static java.lang.reflect.Method mDifficulty;
    private static java.lang.reflect.Method mGeneration;
    private static java.lang.reflect.Method mGetLong;
    private static java.lang.reflect.Method mPutLong;
    private static java.lang.reflect.Method mIsConfirmed;
    private static java.lang.reflect.Method mIsSettled;
    private static java.lang.reflect.Method mSendAll;
    private static java.lang.reflect.Method mByIndex;
    private static java.lang.reflect.Method mOptionName;

    private TianfuLink() {
    }

    public static boolean present() {
        if (disabled) {
            return false;
        }
        if (loaded == null) {
            try {
                loaded = net.neoforged.fml.ModList.get().isLoaded("tianfu");
            } catch (Throwable t) {
                loaded = Boolean.FALSE;
            }
            if (loaded) {
                resolve();
            }
        }
        return loaded != null && loaded;
    }

    /** 反射解析一次；失败即永久降级（不把 tianfu 类型写进任何签名）。 */
    private static void resolve() {
        try {
            dataClass = Class.forName("net.guzhenren.tianfu.TianfuData");
            Class<?> p = net.minecraft.world.entity.player.Player.class;
            mPoints = dataClass.getMethod("points", p);
            mAddPoints = dataClass.getMethod("addPoints", p, int.class);
            mDifficulty = dataClass.getMethod("difficulty", p);
            mGeneration = dataClass.getMethod("generation", p);
            mGetLong = dataClass.getMethod("getLong", p, String.class, long.class);
            mPutLong = dataClass.getMethod("putLong", p, String.class, long.class);
            mIsConfirmed = dataClass.getMethod("isConfirmed", p);
            mIsSettled = dataClass.getMethod("isSettled", p);
            try {
                Class<?> net = Class.forName("net.guzhenren.tianfu.TianfuNet");
                mSendAll = net.getMethod("sendAll", ServerPlayer.class);
            } catch (Throwable ignored) {
                mSendAll = null; // 非致命：只跳过界面刷新
            }
            try {
                // 难度中文名：TianfuDifficulty.byIndex(int) → Option（record）.name()
                Class<?> diff = Class.forName("net.guzhenren.tianfu.TianfuDifficulty");
                mByIndex = diff.getMethod("byIndex", int.class);
                Class<?> option = Class.forName("net.guzhenren.tianfu.TianfuDifficulty$Option");
                mOptionName = option.getMethod("name");
            } catch (Throwable ignored) {
                mByIndex = null; // 非致命：难度名退回档位数字
                mOptionName = null;
            }
        } catch (Throwable t) {
            disabled = true;
            dataClass = null;
            BaishishuMod.LOG.warn("百世书：天命适配不可用（{}），相关传承已隐藏。", t.toString());
        }
    }

    public static boolean available() {
        return present() && !disabled && dataClass != null && mAddPoints != null && mDifficulty != null;
    }

    public static int points(ServerPlayer player) {
        if (!available()) {
            return 0;
        }
        try {
            Object v = mPoints.invoke(null, player);
            return v instanceof Number n ? n.intValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static int difficulty(ServerPlayer player) {
        if (!available()) {
            return -1;
        }
        try {
            Object v = mDifficulty.invoke(null, player);
            return v instanceof Number n ? n.intValue() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 难度中文名（简单/普通/困难/噩梦）；未选返回空串，名字解析失败返回「难度 N」。 */
    public static String difficultyName(ServerPlayer player) {
        int tier = difficulty(player);
        if (tier < 0) {
            return "";
        }
        if (mByIndex != null && mOptionName != null) {
            try {
                Object option = mByIndex.invoke(null, tier);
                Object name = mOptionName.invoke(option);
                if (name instanceof String s && !s.isEmpty()) {
                    return s;
                }
            } catch (Throwable ignored) {
                // 落到数字兜底
            }
        }
        return "难度 " + tier;
    }

    /**
     * 以功绩兑换天赋点：直接叠加到天命点数并刷新天命界面快照。
     * 返回是否写入成功（失败时调用方不得扣功绩）。
     */
    public static boolean grantPoints(ServerPlayer player, int delta) {
        if (!available() || delta <= 0) {
            return false;
        }
        try {
            int now = points(player);
            int add = Math.min(delta, Integer.MAX_VALUE - now);
            if (add <= 0) {
                return false;
            }
            mAddPoints.invoke(null, player, add);
            if (mSendAll != null) {
                mSendAll.invoke(null, player);
            }
            return true;
        } catch (Throwable t) {
            BaishishuMod.LOG.warn("百世书：天赋点兑换写入失败（{}）", t.toString());
            return false;
        }
    }

    public static long generation(ServerPlayer player) {
        if (!available()) {
            return 0;
        }
        try {
            Object v = mGeneration.invoke(null, player);
            return v instanceof Number n ? n.longValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static long marker(ServerPlayer player) {
        try {
            Object v = mGetLong.invoke(null, player, MARKER, 0L);
            return v instanceof Number n ? n.longValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static boolean truthy(java.lang.reflect.Method m, ServerPlayer player) {
        if (m == null) {
            return false;
        }
        try {
            Object v = m.invoke(null, player);
            return v instanceof Boolean b && b;
        } catch (Throwable t) {
            return true; // 读不到就当作已确认，宁可少发不可多发
        }
    }

    public static int state(ServerPlayer player) {
        if (!available()) {
            return UNAVAILABLE;
        }
        PlayerScroll s = net.baishishu.core.ScrollService.peek(player);
        boolean picks = s != null && (s.basics.contains(QIANCHEN) || s.basics.contains(SUHUI));
        if (!picks) {
            return UNAVAILABLE;
        }
        try {
            return generation(player) > marker(player) ? PENDING : GRANTED;
        } catch (Throwable t) {
            return UNAVAILABLE;
        }
    }

    public static int wanted(PlayerScroll s) {
        if (s == null) {
            return 0;
        }
        if (s.basics.contains(SUHUI)) {
            return 2;
        }
        if (s.basics.contains(QIANCHEN)) {
            return 1;
        }
        return 0;
    }

    /**
     * 轮询：天命本世初始化（difficulty != -1）后发放一次。
     * 条件：G > marker && difficulty != -1 && !confirmed && !settled。
     */
    public static void tick(ServerPlayer player) {
        if (!available()) {
            return;
        }
        try {
            PlayerScroll s = net.baishishu.core.ScrollService.peek(player);
            if (s == null || !s.configLocked) {
                return;
            }
            int want = wanted(s);
            if (want <= 0) {
                return;
            }
            if (difficulty(player) == -1) {
                return; // 尚未选难度：天命赠点未落库
            }
            long gen = generation(player);
            if (gen <= marker(player)) {
                return; // 本世已发（或凭据随转世被 wipeAll 清空后重新记账）
            }
            if (truthy(mIsConfirmed, player) || truthy(mIsSettled, player)) {
                return; // 本世已确认/结算，点数无意义
            }
            int now = points(player);
            int delta = Math.min(want, Integer.MAX_VALUE - now);
            if (delta <= 0) {
                return;
            }
            mAddPoints.invoke(null, player, delta);
            mPutLong.invoke(null, player, MARKER, gen);
            if (mSendAll != null) {
                mSendAll.invoke(null, player);
            }
            s.unlocked.add("tianfu_granted_life_" + s.life);
            BaishishuMod.LOG.info("百世书：为 {} 发放天命天赋点 +{}（第 {} 世）",
                    player.getGameProfile().getName(), delta, s.life);
        } catch (Throwable t) {
            disabled = true;
            BaishishuMod.LOG.warn("百世书：天命联动已禁用（{}）", t.toString());
        }
    }
}
