package net.baishishu.compat;

import net.baishishu.BaishishuMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;

/**
 * 蛊真人·恶意（guzhenren_malice）联动适配层 —— 全反射、懒解析、失败即永久降级。
 *
 * 依据（javap 实测 1.3.1-mc98）：
 *  - net.guzhenren.malice.DifficultyState.get(MinecraftServer) → 状态；current() → Difficulty；
 *    isChosen() → 是否已选难度；Difficulty.cn() → 中文名；Difficulty.levelMul() → 等级倍率；
 *    Difficulty 枚举 EASY / NORMAL / HARD / NIGHTMARE（序数 0~3）。
 *  - net.guzhenren.malice.hundred.HundredState.get(MinecraftServer) → 百人劫世界状态，
 *    公开字段 phase(枚举 IDLE/WARNING/ACTIVE)、wave、killed、totalPlanned、finalRaid、
 *    lastResult、participants(Set&lt;UUID&gt;)。
 *
 * 只读：本类不写恶意模组的任何状态，缺失时全部方法返回安全默认值。
 */
public final class MaliceLink {
    /** 一次百人劫观测快照（只读）。 */
    public record Raid(boolean participant, boolean active, int wave, int killed, int planned,
                       boolean finalRaid, boolean cleared, String result) {
        public static final Raid NONE = new Raid(false, false, 0, 0, 0, false, false, "");
    }

    private static Boolean loaded;
    private static volatile boolean disabled;

    private static Method mDifficultyStateGet;
    private static Method mCurrent;
    private static Method mIsChosen;
    private static Method mCn;
    private static Method mLevelMul;

    private static Method mHundredGet;
    private static Field fPhase;
    private static Field fWave;
    private static Field fKilled;
    private static Field fPlanned;
    private static Field fFinal;
    private static Field fResult;
    private static Field fParticipants;

    private MaliceLink() {
    }

    public static boolean present() {
        if (disabled) {
            return false;
        }
        if (loaded == null) {
            try {
                loaded = net.neoforged.fml.ModList.get().isLoaded("guzhenren_malice");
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
            Class<?> ds = Class.forName("net.guzhenren.malice.DifficultyState");
            mDifficultyStateGet = ds.getMethod("get", MinecraftServer.class);
            Class<?> diff = Class.forName("net.guzhenren.malice.Difficulty");
            mCurrent = ds.getMethod("current");
            mIsChosen = ds.getMethod("isChosen");
            mCn = diff.getMethod("cn");
            mLevelMul = diff.getMethod("levelMul");

            Class<?> hs = Class.forName("net.guzhenren.malice.hundred.HundredState");
            mHundredGet = hs.getMethod("get", MinecraftServer.class);
            fPhase = hs.getField("phase");
            fWave = hs.getField("wave");
            fKilled = hs.getField("killed");
            fPlanned = hs.getField("totalPlanned");
            fFinal = hs.getField("finalRaid");
            fResult = hs.getField("lastResult");
            fParticipants = hs.getField("participants");
        } catch (Throwable t) {
            disabled = true;
            BaishishuMod.LOG.warn("百世书：恶意适配不可用（{}），相关联动已关闭。", t.toString());
        }
    }

    public static boolean available() {
        return present() && !disabled && mDifficultyStateGet != null && mHundredGet != null;
    }

    /** 恶意难度档位：0=EASY … 3=NIGHTMARE；-1 表示未选或不可用。 */
    public static int difficultyTier(MinecraftServer server) {
        if (!available() || server == null) {
            return -1;
        }
        try {
            Object state = mDifficultyStateGet.invoke(null, server);
            Object chosen = mIsChosen.invoke(state);
            if (!(chosen instanceof Boolean b) || !b) {
                return -1;
            }
            Object d = mCurrent.invoke(state);
            return d instanceof Enum<?> e ? e.ordinal() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 恶意难度的中文名；未选或不可用时返回空串。 */
    public static String difficultyName(MinecraftServer server) {
        if (!available() || server == null) {
            return "";
        }
        try {
            Object state = mDifficultyStateGet.invoke(null, server);
            Object chosen = mIsChosen.invoke(state);
            if (!(chosen instanceof Boolean b) || !b) {
                return "";
            }
            Object v = mCn.invoke(mCurrent.invoke(state));
            return v instanceof String s ? s : "";
        } catch (Throwable t) {
            return "";
        }
    }

    public static double difficultyMul(MinecraftServer server) {
        if (!available() || server == null) {
            return 1.0;
        }
        try {
            Object state = mDifficultyStateGet.invoke(null, server);
            Object v = mLevelMul.invoke(mCurrent.invoke(state));
            return v instanceof Number n ? n.doubleValue() : 1.0;
        } catch (Throwable t) {
            return 1.0;
        }
    }

    /** 当前百人劫观测：玩家是否参与、进行到第几波、击杀数与计划数。 */
    public static Raid raid(ServerPlayer player) {
        if (!available() || player == null) {
            return Raid.NONE;
        }
        try {
            Object state = mHundredGet.invoke(null, player.server);
            if (state == null) {
                return Raid.NONE;
            }
            Object phaseObj = fPhase.get(state);
            String phase = phaseObj instanceof Enum<?> e ? e.name() : "";
            boolean participant = false;
            Object set = fParticipants.get(state);
            if (set instanceof Set<?> participants) {
                participant = participants.contains(player.getUUID());
            }
            int wave = fWave.getInt(state);
            int killed = fKilled.getInt(state);
            int planned = fPlanned.getInt(state);
            boolean finalRaid = fFinal.getBoolean(state);
            String result = String.valueOf(fResult.get(state));
            boolean active = "ACTIVE".equals(phase);
            boolean cleared = planned > 0 && killed >= planned;
            return new Raid(participant, active, wave, killed, planned, finalRaid, cleared, result);
        } catch (Throwable t) {
            return Raid.NONE;
        }
    }

    /** 给界面用的一行状态；不可用返回空串。 */
    public static String statusLine(ServerPlayer player) {
        if (!available() || player == null) {
            return "";
        }
        String diff = difficultyName(player.server);
        Raid r = raid(player);
        StringBuilder sb = new StringBuilder("恶意：");
        sb.append(diff.isEmpty() ? "难度未选" : "难度 " + diff);
        if (r.active()) {
            sb.append(" · 百人劫第 ").append(r.wave()).append(" 波");
            if (r.planned() > 0) {
                sb.append(" ").append(r.killed()).append("/").append(r.planned());
            }
        } else if (r.planned() > 0) {
            sb.append(" · 上次劫 ").append(r.killed()).append("/").append(r.planned());
        }
        return sb.toString();
    }

    /** 供调试/日志：当前劫的原始 UUID 命中情况，不暴露给界面。 */
    public static boolean isParticipant(ServerPlayer player, UUID id) {
        Raid r = raid(player);
        return r.participant() && player != null && player.getUUID().equals(id);
    }
}
