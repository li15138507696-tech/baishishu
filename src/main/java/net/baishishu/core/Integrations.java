package net.baishishu.core;

import net.baishishu.compat.DaotuLink;
import net.baishishu.compat.MaliceLink;
import net.baishishu.compat.TianfuLink;
import net.baishishu.data.PlayerScroll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 三界联动（天命 / 恶意 / 道途）的统一结算入口。
 *
 * 设计原则：
 *  - 只读外部 mod 的状态，从不改写它们的存档；
 *  - 联动成绩写进 {@link PlayerScroll#linkProgress}（本世键值），转世结算时一次性折成功绩，
 *    结算后随 {@code startNewLife} 清空 ⇒ 同一世不会被重复结算；
 *  - 统计前提与挑战一致：本世配置已锁定（{@code configLocked}），第一世与未配置的世不计分；
 *  - 任一 mod 缺失时代为安全降级，界面显示空串，功绩表不出现对应条目。
 */
public final class Integrations {
    /** 以功绩兑换 1 点天命天赋点的价格。 */
    public static final int TIANFU_POINT_COST = 20;

    // 键与「进度 → 功绩」的折算规则放在零 MC 依赖的 LinkProgressRules 里，
    // 这样结算恢复能在纯 JVM 下被验证（见 SettlementCalculator）。
    private static final String K_TIANFU_DIFF = LinkProgressRules.K_TIANFU_DIFF;
    private static final String K_MALICE_DIFF = LinkProgressRules.K_MALICE_DIFF;
    private static final String K_MALICE_WAVE = LinkProgressRules.K_MALICE_WAVE;
    private static final String K_MALICE_FINAL = LinkProgressRules.K_MALICE_FINAL;
    private static final String K_MALICE_CLEAR = LinkProgressRules.K_MALICE_CLEAR;
    private static final String K_DAOTU_TRIAL = LinkProgressRules.K_DAOTU_TRIAL;
    private static final String K_DAOTU_DAO = LinkProgressRules.K_DAOTU_DAO;

    private Integrations() {
    }

    public static boolean any() {
        return TianfuLink.available() || MaliceLink.available() || DaotuLink.available();
    }

    /**
     * 每 20 tick 采样一次。
     *
     * @return 是否有字段变化（变化时调用方负责标脏）
     */
    public static boolean tick(ServerPlayer player, PlayerScroll s) {
        if (player == null || s == null || !s.configLocked) {
            return false;
        }
        boolean dirty = false;
        Map<String, Integer> p = s.linkProgress;

        if (TianfuLink.available()) {
            int diff = TianfuLink.difficulty(player);
            if (diff >= 0 && p.getOrDefault(K_TIANFU_DIFF, -1) != diff) {
                p.put(K_TIANFU_DIFF, diff);
                dirty = true;
            }
        }

        if (MaliceLink.available()) {
            int tier = MaliceLink.difficultyTier(player.server);
            if (tier >= 0 && p.getOrDefault(K_MALICE_DIFF, -1) != tier) {
                p.put(K_MALICE_DIFF, tier);
                dirty = true;
            }
            MaliceLink.Raid raid = MaliceLink.raid(player);
            if (raid.participant()) {
                if (raid.wave() > p.getOrDefault(K_MALICE_WAVE, 0)) {
                    p.put(K_MALICE_WAVE, raid.wave());
                    dirty = true;
                }
                if (raid.finalRaid() && p.getOrDefault(K_MALICE_FINAL, 0) == 0) {
                    p.put(K_MALICE_FINAL, 1);
                    dirty = true;
                }
                if (raid.cleared() && p.getOrDefault(K_MALICE_CLEAR, 0) == 0) {
                    p.put(K_MALICE_CLEAR, 1);
                    dirty = true;
                }
            }
        }

        if (DaotuLink.available()) {
            DaotuLink.cache(player);
            if (DaotuLink.trial(player).completed() && p.getOrDefault(K_DAOTU_TRIAL, 0) == 0) {
                p.put(K_DAOTU_TRIAL, 1);
                dirty = true;
            }
            if (p.getOrDefault(K_DAOTU_DAO, 0) == 0 && resonates(player, s)) {
                p.put(K_DAOTU_DAO, 1);
                dirty = true;
            }
        }

        return dirty;
    }

    /** 道途共鸣：主道落在本世主修流派（或特色传承）里，id 同名即可直接比对。 */
    public static boolean resonates(Player player, PlayerScroll s) {
        if (player == null || s == null) {
            return false;
        }
        String dao = DaotuLink.cachedDao(player);
        if (dao.isEmpty()) {
            dao = DaotuLink.mainDao(player);
        }
        if (dao.isEmpty()) {
            return false;
        }
        if (s.signature != null && s.signature.equalsIgnoreCase(dao)) {
            return true;
        }
        for (String school : s.mainSchools) {
            if (school != null && school.equalsIgnoreCase(dao)) {
                return true;
            }
        }
        return false;
    }

    /** 本世联动成绩 → 功绩明细（键为界面显示文字）。 */
    public static Map<String, Integer> merit(ServerPlayer player, PlayerScroll s) {
        if (player == null || s == null) {
            return new LinkedHashMap<>();
        }
        return meritFromProgress(s.linkProgress);
    }

    /**
     * 只读进度 → 功绩明细。
     *
     * <p>结算只走这一条：它<b>不碰玩家、不碰外部 mod</b>，只吃一份已落盘的键值表，
     * 所以崩溃恢复时重放得到的数值与当初完全一致（0.3.2 的缺陷 D6）。
     */
    public static Map<String, Integer> meritFromProgress(Map<String, Integer> p) {
        return LinkProgressRules.merit(p);
    }

    /** 百人劫通关额外奖励的永久属性点（每世至多 1 点）。 */
    public static int bonusPoints(PlayerScroll s) {
        return s == null ? 0 : LinkProgressRules.bonusPoints(s.linkProgress);
    }

    /** 同上，只读进度版本（结算与恢复共用）。 */
    public static int bonusPointsFromProgress(Map<String, Integer> p) {
        return LinkProgressRules.bonusPoints(p);
    }

    /** 界面用状态行：每行一个 mod，不可用的 mod 不出现。 */
    public static List<String> lines(ServerPlayer player, PlayerScroll s) {
        List<String> out = new ArrayList<>(3);
        if (player == null) {
            return out;
        }
        if (TianfuLink.available()) {
            String name = TianfuLink.difficultyName(player);
            out.add("天命：" + (name.isEmpty() ? "难度未选" : "难度 " + name) + " · 天赋点 " + TianfuLink.points(player));
        }
        if (MaliceLink.available()) {
            String line = MaliceLink.statusLine(player);
            if (!line.isEmpty()) {
                out.add(line);
            }
        }
        if (DaotuLink.available()) {
            String line = DaotuLink.statusLine(player);
            if (!line.isEmpty()) {
                out.add(resonates(player, s) ? line + " · 共鸣 +10%" : line);
            }
        }
        return out;
    }
}
