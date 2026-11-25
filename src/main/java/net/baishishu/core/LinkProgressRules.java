package net.baishishu.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 三界联动进度的键与折算规则（<b>零 Minecraft 依赖</b>）。
 *
 * <p>为什么单独成类：结算必须能在崩溃恢复时"只吃一份已落盘的键值表"重放出完全相同的数值。
 * 如果折算逻辑挂在 {@link Integrations}（它引用了 {@code ServerPlayer} 等 MC 类型）上，
 * 那 T17–T24 的离线断言就跑不起来，恢复逻辑也就无法被验证。
 *
 * <p>数值与 0.3.2 <b>完全一致</b>，本类只是把同一份公式搬到一个可测的位置。
 */
public final class LinkProgressRules {

    public static final String K_TIANFU_DIFF = "tianfu_diff";
    public static final String K_MALICE_DIFF = "malice_diff";
    public static final String K_MALICE_WAVE = "malice_wave";
    public static final String K_MALICE_FINAL = "malice_final";
    public static final String K_MALICE_CLEAR = "malice_clear";
    public static final String K_DAOTU_TRIAL = "daotu_trial";
    public static final String K_DAOTU_DAO = "daotu_dao";
    /** 「孤影散修」本世全程未入势力标记（1=维持生效，0=已加入宗门/家族而破誓）。 */
    public static final String K_GUYIN_ACTIVE = "guyin_active";

    private LinkProgressRules() {
    }

    /** 联动进度 → 功绩明细（键即界面显示文字，与 0.3.2 相同）。 */
    public static Map<String, Integer> merit(Map<String, Integer> p) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (p == null || p.isEmpty()) {
            return out;
        }
        int tianfu = p.getOrDefault(K_TIANFU_DIFF, -1);
        if (tianfu >= 0) {
            out.put("联动·天命难度", 10 * (tianfu + 1));
        }
        int malice = p.getOrDefault(K_MALICE_DIFF, -1);
        if (malice >= 0) {
            out.put("联动·恶意难度", 5 * (malice + 1));
        }
        int wave = p.getOrDefault(K_MALICE_WAVE, 0);
        if (wave >= 3) {
            out.put("联动·百人劫三波", 15);
        }
        if (wave >= 6) {
            out.put("联动·百人劫六波", 30);
        }
        if (p.getOrDefault(K_MALICE_FINAL, 0) > 0) {
            out.put("联动·百人劫终局", 20);
        }
        if (p.getOrDefault(K_MALICE_CLEAR, 0) > 0) {
            out.put("联动·百人劫通关", 60);
        }
        if (p.getOrDefault(K_DAOTU_TRIAL, 0) > 0) {
            out.put("联动·道途试炼", 40);
        }
        if (p.getOrDefault(K_DAOTU_DAO, 0) > 0) {
            out.put("联动·道途共鸣", 25);
        }
        return out;
    }

    /** 百人劫通关额外奖励的永久属性点：每世至多 1 点。 */
    public static int bonusPoints(Map<String, Integer> p) {
        if (p == null || p.isEmpty()) {
            return 0;
        }
        return p.getOrDefault(K_MALICE_CLEAR, 0) > 0 ? 1 : 0;
    }
}
