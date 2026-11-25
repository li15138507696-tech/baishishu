package net.baishishu.client;

/**
 * 百世书界面色彩规范 —— 古风金轴宣纸卷轴像素风。
 * 参考蛊真人本体属性卷轴配色：金木立轴、暖白宣纸、回纹金饰、矿物颜料墨色。
 */
public final class UIColors {
    private UIColors() {}

    // ==================== 背景遮罩 ====================
    /** 半透明世界遮罩，保留后方世界景深 */
    public static final int OVERLAY = 0x8C000000;

    // ==================== 卷轴金木系 ====================
    /** 卷轴深棕像素描边 */
    public static final int ROLLER_OUTLINE = 0xFF3E2C0D;
    /** 卷轴铜褐暗部 */
    public static final int ROLLER_DARK = 0xFF6F5414;
    /** 卷轴古铜中间调 */
    public static final int ROLLER_MID = 0xFF9F7F20;
    /** 卷轴鎏金主色 */
    public static final int ROLLER_GOLD = 0xFFC8A530;
    /** 卷轴亮金高光 */
    public static final int ROLLER_HIGHLIGHT = 0xFFE6C84F;
    /** 横条内沿镶边 */
    public static final int BAR_INNER_RIM = 0xFFB89B54;

    // ==================== 宣纸卷面系 ====================
    /** 宣纸上部暖白 */
    public static final int PAPER_TOP = 0xFFEDE4C9;
    /** 宣纸下部微黄 */
    public static final int PAPER_BOTTOM = 0xFFE5D9B8;
    /** 宣纸基础底色 */
    public static final int PAPER_BASE = 0xFFEAE0C3;
    /** 宣纸极淡纤维斑点 */
    public static final int PAPER_SPECKLE = 0x0F8A7040;
    /** 内框线与中式回纹角饰金 */
    public static final int ORNAMENT_GOLD = 0xFFA6852E;

    // ==================== 切角宣纸条 / 卡片系 ====================
    /** 宣纸条金棕边框 */
    public static final int PILL_BORDER = 0xFF9B792C;
    /** 宣纸条悬停亮金边框 */
    public static final int PILL_BORDER_HOVER = 0xFFB88F28;
    /** 宣纸条选中深金边框 */
    public static final int PILL_BORDER_SELECTED = 0xFF7B5B14;
    /** 宣纸条常规底色 */
    public static final int PILL_FILL = 0xFFDFCFA4;
    /** 宣纸条悬停底色 */
    public static final int PILL_FILL_HOVER = 0xFFECE0BA;
    /** 宣纸条选中淡青玉底色 */
    public static final int PILL_FILL_SELECTED = 0xFFDFE6C2;
    /** 宣纸条上沿柔和内高光 */
    public static final int PILL_INNER_LIGHT = 0xFFEADCB8;
    /** 宣纸条下沿柔和内阴影 */
    public static final int PILL_INNER_SHADOW = 0xFFCCB884;

    // ==================== 页签 & 按钮系 ====================
    /** 顶部未选中卷轴页签底色 */
    public static final int TAB_SCROLL_FILL = 0xFFD2B979;
    /** 顶部未选中卷轴页签描边 */
    public static final int TAB_SCROLL_EDGE = 0xFF4A3410;
    /** 顶部未选中卷轴上下卷边高光 */
    public static final int TAB_SCROLL_ROLL = 0xFFEAD7A0;
    /** 顶部未选中卷轴页签文字（带投影） */
    public static final int TAB_SCROLL_TEXT = 0xFFFFF1A8;
    /** 顶部悬停卷轴页签底色 */
    public static final int TAB_SCROLL_HOVER = 0xFFE2CC92;
    /** 顶部悬停卷轴页签文字 */
    public static final int TAB_SCROLL_TEXT_HOVER = 0xFFFFF8CE;

    /** 顶部选中页签亮宣纸底色 */
    public static final int TAB_ACTIVE_FILL = 0xFFF4E9C6;
    /** 顶部选中页签金边 */
    public static final int TAB_ACTIVE_BORDER = 0xFFB58C26;

    /** 常规宣纸按钮底色 */
    public static final int BTN_FILL = 0xFFE5D6AC;
    /** 常规宣纸按钮悬停底色 */
    public static final int BTN_FILL_HOVER = 0xFFF2E6C2;
    /** 常规宣纸按钮禁用底色 */
    public static final int BTN_FILL_DISABLED = 0xFFD0C39E;
    /** 常规宣纸按钮边框 */
    public static final int BTN_BORDER = 0xFF6F531A;
    /** 常规宣纸按钮禁用边框 */
    public static final int BTN_BORDER_DISABLED = 0xFF9A8B68;

    /** 重要鎏金按钮顶部 */
    public static final int GOLD_BTN_TOP = 0xFFD9B643;
    /** 重要鎏金按钮底部 */
    public static final int GOLD_BTN_BOTTOM = 0xFFA9831E;
    /** 重要鎏金按钮悬停顶部 */
    public static final int GOLD_BTN_HOVER_TOP = 0xFFE8C858;
    /** 重要鎏金按钮悬停底部 */
    public static final int GOLD_BTN_HOVER_BOTTOM = 0xFFBC9629;
    /** 重要鎏金按钮禁用底色 */
    public static final int GOLD_BTN_DISABLED = 0xFFB8AB88;
    /** 重要鎏金按钮文字 */
    public static final int GOLD_BTN_TEXT = 0xFFFFF7D8;
    /** 重要鎏金按钮禁用文字 */
    public static final int GOLD_BTN_TEXT_DISABLED = 0xFF7D7054;

    // ==================== 矿物颜料文字色系 ====================
    /** 主墨色（深褐墨） */
    public static final int INK_DARK = 0xFF3A2812;
    /** 次要文字（淡褐） */
    public static final int INK_MUTED = 0xFF755D36;
    /** 朱砂红（生命、警告、代价） */
    public static final int INK_CRIMSON = 0xFF9E1F1F;
    /** 石青色（境界、阶位、真元） */
    public static final int INK_CYAN = 0xFF1B86A8;
    /** 铜绿/松绿（精力、气运、已完成、增益） */
    public static final int INK_GREEN = 0xFF2B7A29;
    /** 紫晶墨（念头、特色传承） */
    public static final int INK_PURPLE = 0xFF7A2898;
    /** 泥金色（寿元、功绩、里程碑） */
    public static final int INK_GOLD = 0xFFA86A0E;
    /** 赭石橙（攻击力） */
    public static final int INK_ORANGE = 0xFFB03A1E;
    /** 靛蓝（护甲） */
    public static final int INK_BLUE = 0xFF2C5C9E;

    /** 柔和投影 */
    public static final int SHADOW = 0x482B1D08;

    /**
     * 按百世书七项基础属性 ID 返回对应的矿物颜料墨色。
     */
    public static int statColor(String statId) {
        if (statId == null) return INK_DARK;
        return switch (statId) {
            case "health" -> INK_CRIMSON;
            case "energy" -> INK_GREEN;
            case "thought" -> INK_PURPLE;
            case "attack" -> INK_ORANGE;
            case "armor" -> INK_BLUE;
            case "fortune" -> INK_CYAN;
            case "lifespan" -> INK_GOLD;
            default -> INK_DARK;
        };
    }
}
