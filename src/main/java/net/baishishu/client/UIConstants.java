package net.baishishu.client;

/**
 * 百世书界面统一几何规范 —— 640x360 虚拟画布上的卷轴布局常量。
 * 在 1080p (GUI Scale 3) / 720p (GUI Scale 2) 下实现 1:1 整数像素对齐。
 */
public final class UIConstants {
    private UIConstants() {}

    // ==================== 虚拟逻辑画布 ====================
    /** 虚拟逻辑宽度 */
    public static final int SCREEN_WIDTH = 640;
    /** 虚拟逻辑高度 */
    public static final int SCREEN_HEIGHT = 360;

    // ==================== 主卷轴主体几何 ====================
    /** 左右立体金木立轴宽度 */
    public static final int ROLLER_W = 24;
    /** 左立轴起始 X */
    public static final int SCROLL_LEFT_ROLLER_X = 32;
    /** 右立轴起始 X */
    public static final int SCROLL_RIGHT_ROLLER_X = 556;
    /** 宣纸与上下金框起始 X */
    public static final int SCROLL_BODY_X = 56;
    /** 宣纸与上下金框宽度 */
    public static final int SCROLL_BODY_W = 500;
    /** 上鎏金边框起始 Y */
    public static final int SCROLL_TOP_BAR_Y = 35;
    /** 上下鎏金边框高度 */
    public static final int SCROLL_BAR_H = 12;
    /** 宣纸卷面起始 Y */
    public static final int SCROLL_INNER_Y = 47;
    /** 宣纸卷面高度（底边 y = 319，下金框 319..331） */
    public static final int SCROLL_INNER_H = 272;

    // ==================== 顶部展开小卷轴页签 ====================
    /** 第一个页签起始 X */
    public static final int TAB_START_X = 72;
    /** 页签起始 Y */
    public static final int TAB_Y = 11;
    /** 页签宽度 */
    public static final int TAB_W = 84;
    /** 页签高度 */
    public static final int TAB_H = 24;
    /** 页签间距 */
    public static final int TAB_GAP = 12;

    // ==================== 右侧悬挂小卷轴牌 ====================
    /** 右侧立轴外挂牌起始 X（紧贴右立轴外沿） */
    public static final int SIDE_TAG_X = 580;
    /** 右侧立轴外挂牌宽度 */
    public static final int SIDE_TAG_W = 54;

    // ==================== 宣纸内安全排版区 ====================
    /** 卷面内左安全边界 X */
    public static final int INNER_LEFT = 64;
    /** 卷面内上安全边界 Y */
    public static final int INNER_TOP = 55;
    /** 卷面内安全区总宽度（64..548） */
    public static final int INNER_W = 484;
    /** 卷面内安全区总高度（55..311） */
    public static final int INNER_H = 256;
}
