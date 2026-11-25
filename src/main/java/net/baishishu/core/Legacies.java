package net.baishishu.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 特色传承与历史基础传承目录。 */
public final class Legacies {
    private static final Map<String, Legacy> ALL = new LinkedHashMap<>();

    public static final String ZHUANXIU = "zhuanxiu_zhi_shi";
    public static final String SANDAO = "sandao_tongxiu";
    public static final String KUXIU = "kuxiu_zhi_lu";
    public static final String NIMING = "niming_zhi_tu";
    public static final String CANYI = "qianshi_canyi";
    public static final String GUYIN = "guyin_sanxiu";
    public static final String MINGWANG = "sushi_mingwang";
    public static final String YUCAI = "qianshi_yucai";

    public static final String BASIC_SCHOOL = "basic_school_gain";
    /** 天命联动（可选）：互斥，最多选一种，占一个基础槽。 */
    public static final String TIANFU_QIANCHEN = "tianfu_root_qianchen";
    public static final String TIANFU_SUHUI = "tianfu_root_suhui";

    static {
        sig(ZHUANXIU, "专修之誓", 10,
                "主修成长加快，其余流派成长减慢，允许兼修。",
                "主修流派熟练度收益 ×1.30，其他流派 ×0.70。主修本世锁定，下一世才能更换。", 1, false);
        sig(SANDAO, "三道同修", 30,
                "同时修三道，三门皆精，余者皆疏。",
                "选定三个流派收益 ×1.15，其他流派 ×0.80。", 3, false);
        sig(KUXIU, "苦修之路", 30,
                "心无旁骛，本世舍弃基础属性加点。",
                "全部流派收益 ×1.20，本世不能分配属性点。", 0, false);
        sig(NIMING, "逆命之途", 30,
                "以命换命，逆境中求得更多。",
                "本世挑战功绩 ×1.50，普通可调整的受伤量 ×1.15（虚空等绕过常规伤害处理的特殊伤害不受影响）。", 0, false);
        sig(CANYI, "前世残忆", 40,
                "承继上世最高流派部分底蕴，可配属性点减半。",
                "确认后继承上一世最高有效新增流派 15% 熟练度（默认封顶 5000，不计入本世有效新增以防循环刷功绩）；其余流派成长 ×0.75，本世可配属性点上限减半。",
                0, false);
        sig(GUYIN, "孤影散修", 35,
                "不入宗门家族期间，流派成长与挑战功绩 ×1.25。",
                "本世保持散修无籍状态时全部流派成长 ×1.25、挑战功绩 ×1.25；一旦加入任意宗门或家族，本世加成即刻失效。",
                0, true);
        sig(MINGWANG, "宿世名望", 25,
                "携前世声望入局五域，全流派成长 ×0.90。",
                "本世开局自动获得额外初始名声（默认 +30，投胎重塑于建角完成后发放），代价是本世全部流派成长 ×0.90。",
                0, true);
        sig(YUCAI, "前世余财", 35,
                "开局领取前世留存元石，全流派成长 ×0.90。",
                "本世开局通过五域元石账本发放一次性元石（默认 1000，幂等防重发，背包不足自动暂存待领），代价是本世全部流派成长 ×0.90。",
                0, true);

        supply("supply_bread", "面包", 16, "minecraft:bread");
        supply("supply_torch", "火把", 32, "minecraft:torch");
        supply("supply_oak_log", "橡木原木", 16, "minecraft:oak_log");
        supply("supply_iron", "铁锭", 8, "minecraft:iron_ingot");
        supply("supply_arrow", "箭", 32, "minecraft:arrow");
        supply("supply_golden_apple", "金苹果", 1, "minecraft:golden_apple");

        basic("basic_max_health", "最大生命 +2", "最大生命值 +2。");
        basic("basic_armor", "护甲 +1", "护甲值 +1。");
        basic("basic_speed", "移动速度 +5%", "移动速度 +5%。");
        basic("basic_fall", "摔落伤害 -10%", "摔落伤害 -10%。");
        basic("basic_xp", "经验拾取 +10%", "原版经验拾取 +10%。");
        basic(BASIC_SCHOOL, "流派精进 +5%", "选定一个流派，其熟练度收益 +5%（与特色倍率相乘）。");

        // 天命联动：仅在检测到兼容的天命时可用；未安装/不兼容时界面隐藏并说明原因。
        ALL.put(TIANFU_QIANCHEN, new Legacy(TIANFU_QIANCHEN, Legacy.Kind.BASIC, "前尘慧根", 20,
                "天赋：本世额外 1 点天赋点（需天命，与「宿慧深藏」互斥）。",
                "在天命本世初始化与难度赠点完成后发放一次；不覆盖天命数据，不重复计算已有世代奖励。", "",
                0, List.of()));
        ALL.put(TIANFU_SUHUI, new Legacy(TIANFU_SUHUI, Legacy.Kind.BASIC, "宿慧深藏", 50,
                "天赋：本世额外 2 点天赋点（需天命，与「前尘慧根」互斥）。",
                "在天命本世初始化与难度赠点完成后发放一次；不覆盖天命数据，不重复计算已有世代奖励。", "",
                0, List.of()));
    }

    private static void sig(String id, String name, int cost, String summary, String effect,
                            int picks, boolean libraryOnly) {
        ALL.put(id, new Legacy(id, Legacy.Kind.SIGNATURE, name, cost, summary, effect, "",
                picks, List.of(), libraryOnly));
    }

    private static void supply(String id, String name, int count, String item) {
        ALL.put(id, new Legacy(id, Legacy.Kind.BASIC, name, 10,
                "开局补给：" + name + " ×" + count + "。",
                "每世仅领取一次；背包放不下时留在书中待领。", "", 0, List.of(item + "|" + count)));
    }

    private static void basic(String id, String name, String effect) {
        ALL.put(id, new Legacy(id, Legacy.Kind.BASIC, name, 10, effect, "本世生效，转世后撤销。", "",
                BASIC_SCHOOL.equals(id) ? 1 : 0, List.of()));
    }

    public static Legacy get(String id) {
        return id == null ? null : ALL.get(id);
    }

    public static List<Legacy> all() {
        return Collections.unmodifiableList(new ArrayList<>(ALL.values()));
    }

    public static List<Legacy> of(Legacy.Kind kind) {
        List<Legacy> out = new ArrayList<>();
        for (Legacy l : ALL.values()) {
            if (l.kind() == kind) {
                out.add(l);
            }
        }
        return out;
    }

    /** 按是否启用 11.22 五域联动库过滤可展示/可选取的特色传承。 */
    public static List<Legacy> signatures(boolean libAvailable) {
        List<Legacy> out = new ArrayList<>();
        for (Legacy l : ALL.values()) {
            if (l.kind() == Legacy.Kind.SIGNATURE && (!l.libraryOnly() || libAvailable)) {
                out.add(l);
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** 是否符合"最多 2 个基础槽、1 个特色槽"的规则。 */
    public static int basicSlotCount() {
        return 2;
    }
}
