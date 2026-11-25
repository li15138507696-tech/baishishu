package net.baishishu.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本体流派熟练度字段目录（证据：JingJieBaoCunProcedure 重置清单里的 46 个 liupai_* putfield；
 * 字段名与 10.20 内嵌本体一致）。
 *
 * 字段名是稳定 ID 的来源，中文名用于界面显示；显示名以本体「X道心得」物品名为依据，
 * 其中 huadao / daodao / jindao2 / yundao2 的中文名尚未在运行时逐项核对，见 docs/证据清单.md。
 */
public final class Schools {
    public record School(String id, String field, String name) {
    }

    private static final Map<String, School> BY_ID = new LinkedHashMap<>();
    private static final Map<String, School> BY_FIELD = new LinkedHashMap<>();

    static {
        register("gudao", "Liupai_gudao", "骨道");
        register("andao", "liupai_andao", "暗道");
        register("bianhuadao", "liupai_bianhuadao", "变化道");
        register("bingdao", "liupai_bingdao", "冰道");
        register("bingxuedao", "liupai_bingxuedao", "冰雪道");
        register("dandao", "liupai_dandao", "丹道");
        register("daodao", "liupai_daodao", "刀道");
        register("dudao", "liupai_dudao", "毒道");
        register("feixingdao", "liupai_feixingdao", "飞行道");
        register("fengdao", "liupai_fengdao", "风道");
        register("guangdao", "liupai_guangdao", "光道");
        register("huadao", "liupai_huadao", "花道");
        register("huandao", "liupai_huandao", "幻道");
        register("hundao", "liupai_hundao", "魂道");
        register("jiandao", "liupai_jiandao", "剑道");
        register("jindao", "liupai_jindao", "金道");
        register("jindao2", "liupai_jindao2", "金道·其二");
        register("leidao", "liupai_leidao", "雷道");
        register("liandao", "liupai_liandao", "炼道");
        register("lidao", "liupai_lidao", "力道");
        register("lvdao", "liupai_lvdao", "律道");
        register("mengdao", "liupai_mengdao", "梦道");
        register("mudao", "liupai_mudao", "木道");
        register("nudao", "liupai_nudao", "奴道");
        register("qidao", "liupai_qidao", "气道");
        register("qingmeidao", "liupai_qingmeidao", "情魅道");
        register("rendao", "liupai_rendao", "人道");
        register("shidao", "liupai_shidao", "食道");
        register("shuidao", "liupai_shuidao", "水道");
        register("tiandao", "liupai_tiandao", "天道");
        register("toudao", "liupai_toudao", "偷道");
        register("tudao", "liupai_tudao", "土道");
        register("xindao", "liupai_xindao", "心道");
        register("xingdao", "liupai_xingdao", "星道");
        register("xudao", "liupai_xudao", "虚道");
        register("xuedao", "liupai_xuedao", "血道");
        register("yandao", "liupai_yandao", "炎道");
        register("yindao", "liupai_yindao", "音道");
        register("yingdao", "liupai_yingdao", "影道");
        register("yudao", "liupai_yudao", "宇道");
        register("yuedao", "liupai_yuedao", "月道");
        register("yundao", "liupai_yundao", "云道");
        register("yundao2", "liupai_yundao2", "云道·其二");
        register("zhendao", "liupai_zhendao", "阵道");
        register("zhidao", "liupai_zhidao", "智道");
        register("zhoudao", "liupai_zhoudao", "宙道");
    }

    private static void register(String id, String field, String name) {
        School s = new School(id, field, name);
        BY_ID.put(id, s);
        BY_FIELD.put(field, s);
    }

    public static List<School> all() {
        return Collections.unmodifiableList(new ArrayList<>(BY_ID.values()));
    }

    public static School byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static School byField(String field) {
        return field == null ? null : BY_FIELD.get(field);
    }

    public static String nameOf(String id) {
        School s = byId(id);
        return s == null ? (id == null ? "?" : id) : s.name();
    }

    /** 本体流派等级门槛（证据：LiupaiandaoProcedure 的 ldc2_w 比较常量）。 */
    public static final double[] GRADE_THRESHOLDS = {100.0, 500.0, 1000.0, 5000.0, 10000.0, 50000.0, 100000.0, 500000.0, 1000000.0};
    public static final String[] GRADE_NAMES = {"无", "普通", "准大师", "大师", "准宗师", "宗师", "准大宗师", "大宗师", "无上大宗师", "道主"};

    public static String gradeName(double value) {
        int idx = 0;
        for (int i = 0; i < GRADE_THRESHOLDS.length; i++) {
            if (value > GRADE_THRESHOLDS[i]) {
                idx = i + 1;
            }
        }
        return GRADE_NAMES[Math.min(idx, GRADE_NAMES.length - 1)];
    }
}
