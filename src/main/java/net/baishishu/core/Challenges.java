package net.baishishu.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Challenges {
    private static final Map<String, Challenge> ALL = new LinkedHashMap<>();

    static {
        add(new Challenge("school_1000", "一门千锤", "一个流派本世有效新增熟练度达到 1000。", 20, Challenge.Type.SCHOOL_SINGLE, 1000));
        add(new Challenge("school_10000", "万炼成道", "一个流派本世有效新增熟练度达到 10000。", 60, Challenge.Type.SCHOOL_SINGLE, 10000));
        add(new Challenge("three_1000", "三途并进", "三个流派分别有效新增熟练度达到 1000。", 40, Challenge.Type.SCHOOL_THREE, 1000));
        add(new Challenge("rank_up_3", "跻身三转", "从三转以下实际成长至三转。", 40, Challenge.Type.RANK_UP, 3));
        add(new Challenge("biomes_10", "行遍山川", "到访 10 种不同生物群系。", 20, Challenge.Type.BIOMES, 10));
        add(new Challenge("kills_10", "斩尽异类", "亲自击杀 10 种不同敌对生物类型。", 30, Challenge.Type.KILLS, 10));

        // 0.5.0：11.22 五域江湖挑战（10.4 / 10.20 下自动隐藏并禁止选取）
        add(new Challenge("wuyu_faction_elder", "位极人臣", "在宗门或家族晋升至长老/家老及以上职阶。", 35,
                Challenge.Type.FACTION_ELDER, 1, true));
        add(new Challenge("wuyu_faction_leader", "开宗立派", "创建一方势力，或登顶成为掌门/族长。", 55,
                Challenge.Type.FACTION_FOUND_OR_LEADER, 1, true));
        add(new Challenge("wuyu_domains_3", "纵横五域", "本世亲身踏足五域中至少 3 个大域。", 30,
                Challenge.Type.WUYU_DOMAINS, 3, true));
        add(new Challenge("wuyu_social_bond", "情义江湖", "本世在五域新结义或结为道侣至少 1 人。", 25,
                Challenge.Type.SOCIAL_BOND, 1, true));
        add(new Challenge("wuyu_standing_50", "威震天下", "本世名声或道德绝对值突破 50（须从 50 以下成长）。", 35,
                Challenge.Type.STANDING_PEAK, 50, true));
    }

    private static void add(Challenge c) {
        ALL.put(c.id(), c);
    }

    public static Challenge get(String id) {
        return id == null ? null : ALL.get(id);
    }

    public static List<Challenge> all() {
        return Collections.unmodifiableList(new ArrayList<>(ALL.values()));
    }

    /** 按是否启用 11.22 五域联动库过滤可展示/可选取的挑战。 */
    public static List<Challenge> available(boolean libAvailable) {
        List<Challenge> out = new ArrayList<>();
        for (Challenge c : ALL.values()) {
            if (!c.libraryOnly() || libAvailable) {
                out.add(c);
            }
        }
        return Collections.unmodifiableList(out);
    }
}
