package net.baishishu.core;

import java.util.Collection;

/**
 * 百世书卷轴皮肤（零 Minecraft 依赖）：随有效历世里程碑解锁，同步用于主界面与转世过场。
 */
public enum ScrollTheme {
    GOLD(
            "gold", "鎏金古轴", 0, "", "古风鎏金立轴配暖白宣纸", 0xFFC8A530,
            new int[]{
                    0xFF3E2C0D, 0xFF5A4210, 0xFF7B5D17, 0xFF9C7A1F,
                    0xFFBC9729, 0xFFD4B038, 0xFFE3C44A, 0xFFEDD260,
                    0xFFF2DC76, 0xFFE6C84F, 0xFFD2AD36, 0xFFBA9427,
                    0xFFA37E1E, 0xFF8C6B18, 0xFF795B14, 0xFF694E11,
                    0xFF5E4610, 0xFF56400F, 0xFF4E390D, 0xFF46330C,
                    0xFF3E2C0D, 0xFF533D0F, 0xFF48350E, 0xFF3E2C0D
            },
            0xFF3E2C0D, 0xFF6F5414, 0xFF9F7F20, 0xFFC8A530, 0xFFE6C84F, 0xFFB89B54,
            0xFFEDE4C9, 0xFFE5D9B8, 0x0F8A7040, 0xFFA6852E,
            0xFF9B792C, 0xFFB88F28, 0xFF7B5B14,
            0xFFDFCFA4, 0xFFECE0BA, 0xFFDFE6C2, 0xFFEADCB8, 0xFFCCB884,
            0xFFD2B979, 0xFF4A3410, 0xFFEAD7A0, 0xFFFFF1A8, 0xFFE2CC92, 0xFFFFF8CE, 0xFFF4E9C6, 0xFFB58C26,
            0x16FFE89A, 0x22FFF2BA
    ),
    BAMBOO(
            "bamboo", "青竹木轴", 1, "milestone_lives_1", "翠竹立轴配竹青素宣", 0xFF5FA148,
            new int[]{
                    0xFF1A2F17, 0xFF284623, 0xFF386030, 0xFF497C3E,
                    0xFF5C984C, 0xFF6FAF5C, 0xFF84C46D, 0xFF99D680,
                    0xFFB0E496, 0xFF94D17B, 0xFF79B663, 0xFF619B4F,
                    0xFF4F8240, 0xFF416D35, 0xFF365B2C, 0xFF2E4D25,
                    0xFF274220, 0xFF22391C, 0xFF1F3319, 0xFF1C2E17,
                    0xFF1A2F17, 0xFF264021, 0xFF1E351A, 0xFF1A2F17
            },
            0xFF1A2F17, 0xFF2E4D25, 0xFF4E7D40, 0xFF69A357, 0xFF9BD983, 0xFF79A366,
            0xFFE9F0DF, 0xFFDCE7CF, 0x0E3D6B35, 0xFF558546,
            0xFF588249, 0xFF71A65D, 0xFF3D6430,
            0xFFD8E4CB, 0xFFE5EEDB, 0xFFCEDFC1, 0xFFEAF2E1, 0xFFB9CBA7,
            0xFF5C854B, 0xFF1D3319, 0xFFA2C98A, 0xFFF5FFE6, 0xFF6C9A59, 0xFFFFFFFF, 0xFFF1F7EA, 0xFF4D803D,
            0x16B8F29B, 0x22DCFFC4
    ),
    BRONZE(
            "bronze", "玄铜古轴", 3, "milestone_lives_3", "玄铜古轴配旧赭古纸", 0xFF9C724A,
            new int[]{
                    0xFF241A13, 0xFF38291E, 0xFF4F3B2B, 0xFF674E38,
                    0xFF816347, 0xFF997755, 0xFFB08C66, 0xFFC29F79,
                    0xFFD2B28D, 0xFFB9956F, 0xFF9F7C59, 0xFF866748,
                    0xFF70543A, 0xFF5E4530, 0xFF4F3A28, 0xFF433122,
                    0xFF392A1D, 0xFF312419, 0xFF2B2016, 0xFF261C14,
                    0xFF241A13, 0xFF3A4942, 0xFF29211B, 0xFF241A13
            },
            0xFF241A13, 0xFF433122, 0xFF6C513A, 0xFF8E6C4D, 0xFFC09C75, 0xFF7D6B55,
            0xFFEDE2D3, 0xFFE2D3C0, 0x0F5E4530, 0xFF856242,
            0xFF7D5D40, 0xFF9E7752, 0xFF593F29,
            0xFFDECDB9, 0xFFEADCCE, 0xFFD2DEC7, 0xFFEEDFD0, 0xFFC2AD95,
            0xFF6E533B, 0xFF291D14, 0xFFB89572, 0xFFFFEFC8, 0xFF816347, 0xFFFFF8E2, 0xFFF4EBDF, 0xFF735336,
            0x16E8BE92, 0x22FAD8B4
    ),
    JADE(
            "jade", "寒玉白轴", 5, "milestone_lives_5", "寒玉古轴配冰素玉笺", 0xFF7BB3BD,
            new int[]{
                    0xFF20383E, 0xFF2E5058, 0xFF3E6A73, 0xFF51858F,
                    0xFF679EA8, 0xFF7FB5BF, 0xFF99CAD2, 0xFFB3DCE2,
                    0xFFD0EFF4, 0xFFAED7DE, 0xFF90BFC7, 0xFF74A5AE,
                    0xFF5E8E97, 0xFF4C7982, 0xFF3F666E, 0xFF34565D,
                    0xFF2D4A50, 0xFF274045, 0xFF23393E, 0xFF203439,
                    0xFF20383E, 0xFF365960, 0xFF253D42, 0xFF20383E
            },
            0xFF20383E, 0xFF35575E, 0xFF578891, 0xFF78ADB6, 0xFFC1E6EC, 0xFF8DB4BB,
            0xFFECF4F5, 0xFFE0ECEE, 0x0E3D727D, 0xFF4C808A,
            0xFF5A8A94, 0xFF72ABB6, 0xFF36626B,
            0xFFD6E4E7, 0xFFE4EFF1, 0xFFCEE3DC, 0xFFEDF5F6, 0xFFB6C9CD,
            0xFF4F7E88, 0xFF1E353A, 0xFF9AC9D1, 0xFFF2FCFF, 0xFF61949E, 0xFFFFFFFF, 0xFFF2F9FA, 0xFF4B7F89,
            0x16B4EDF5, 0x22DCFBFF
    ),
    AMETHYST(
            "amethyst", "紫金仙轴", 10, "milestone_lives_10", "紫金古轴配霞云仙卷", 0xFF9C5EC2,
            new int[]{
                    0xFF2A1438, 0xFF3E1F52, 0xFF542B6E, 0xFF6B398B,
                    0xFF8348A8, 0xFF9B5CC2, 0xFFB174D6, 0xFFC58EE6,
                    0xFFDBA9F5, 0xFFC086E0, 0xFFA468C7, 0xFF8950AB,
                    0xFF734091, 0xFF60347A, 0xFF502B66, 0xFF432356,
                    0xFF3A1E4A, 0xFF331A41, 0xFF2E173B, 0xFF291534,
                    0xFF2A1438, 0xFF5B3D70, 0xFF321A40, 0xFF2A1438
            },
            0xFF2A1438, 0xFF48245E, 0xFF733F94, 0xFF975BBF, 0xFFD9A6F5, 0xFFA67EB8,
            0xFFF1E9F5, 0xFFE6DAEC, 0x0F7A419E, 0xFF8E5AA6,
            0xFF7F5296, 0xFFA36CC0, 0xFF59316E,
            0xFFE2D4EA, 0xFFEDE3F2, 0xFFD6E3CF, 0xFFF3ECF7, 0xFFC6B3D1,
            0xFF6D4387, 0xFF2B1438, 0xFFC596DE, 0xFFFFF2B2, 0xFF80519E, 0xFFFFF9D8, 0xFFF6EFFA, 0xFF7D489E,
            0x16E3AEFF, 0x22F4D6FF
    );

    private final String id;
    private final String name;
    private final int requiredLives;
    private final String milestoneKey;
    private final String description;
    private final int swatchColor;

    private final int[] rollerProfile;
    private final int rollerOutline;
    private final int rollerDark;
    private final int rollerMid;
    private final int rollerGold;
    private final int rollerHighlight;
    private final int barInnerRim;

    private final int paperTop;
    private final int paperBottom;
    private final int paperSpeckle;
    private final int ornamentGold;

    private final int pillBorder;
    private final int pillBorderHover;
    private final int pillBorderSelected;
    private final int pillFill;
    private final int pillFillHover;
    private final int pillFillSelected;
    private final int pillInnerLight;
    private final int pillInnerShadow;

    private final int tabScrollFill;
    private final int tabScrollEdge;
    private final int tabScrollRoll;
    private final int tabScrollText;
    private final int tabScrollHover;
    private final int tabScrollTextHover;
    private final int tabActiveFill;
    private final int tabActiveBorder;

    private final int sweepOuter;
    private final int sweepCore;

    ScrollTheme(
            String id, String name, int requiredLives, String milestoneKey, String description, int swatchColor,
            int[] rollerProfile,
            int rollerOutline, int rollerDark, int rollerMid, int rollerGold, int rollerHighlight, int barInnerRim,
            int paperTop, int paperBottom, int paperSpeckle, int ornamentGold,
            int pillBorder, int pillBorderHover, int pillBorderSelected,
            int pillFill, int pillFillHover, int pillFillSelected, int pillInnerLight, int pillInnerShadow,
            int tabScrollFill, int tabScrollEdge, int tabScrollRoll, int tabScrollText,
            int tabScrollHover, int tabScrollTextHover, int tabActiveFill, int tabActiveBorder,
            int sweepOuter, int sweepCore
    ) {
        this.id = id;
        this.name = name;
        this.requiredLives = requiredLives;
        this.milestoneKey = milestoneKey;
        this.description = description;
        this.swatchColor = swatchColor;
        this.rollerProfile = rollerProfile;
        this.rollerOutline = rollerOutline;
        this.rollerDark = rollerDark;
        this.rollerMid = rollerMid;
        this.rollerGold = rollerGold;
        this.rollerHighlight = rollerHighlight;
        this.barInnerRim = barInnerRim;
        this.paperTop = paperTop;
        this.paperBottom = paperBottom;
        this.paperSpeckle = paperSpeckle;
        this.ornamentGold = ornamentGold;
        this.pillBorder = pillBorder;
        this.pillBorderHover = pillBorderHover;
        this.pillBorderSelected = pillBorderSelected;
        this.pillFill = pillFill;
        this.pillFillHover = pillFillHover;
        this.pillFillSelected = pillFillSelected;
        this.pillInnerLight = pillInnerLight;
        this.pillInnerShadow = pillInnerShadow;
        this.tabScrollFill = tabScrollFill;
        this.tabScrollEdge = tabScrollEdge;
        this.tabScrollRoll = tabScrollRoll;
        this.tabScrollText = tabScrollText;
        this.tabScrollHover = tabScrollHover;
        this.tabScrollTextHover = tabScrollTextHover;
        this.tabActiveFill = tabActiveFill;
        this.tabActiveBorder = tabActiveBorder;
        this.sweepOuter = sweepOuter;
        this.sweepCore = sweepCore;
    }

    public String id() { return id; }
    public String displayName() { return name; }
    public int requiredLives() { return requiredLives; }
    public String milestoneKey() { return milestoneKey; }
    public String description() { return description; }
    public int swatchColor() { return swatchColor; }
    public int[] rollerProfile() { return rollerProfile; }
    public int rollerOutline() { return rollerOutline; }
    public int rollerDark() { return rollerDark; }
    public int rollerMid() { return rollerMid; }
    public int rollerGold() { return rollerGold; }
    public int rollerHighlight() { return rollerHighlight; }
    public int barInnerRim() { return barInnerRim; }
    public int paperTop() { return paperTop; }
    public int paperBottom() { return paperBottom; }
    public int paperSpeckle() { return paperSpeckle; }
    public int ornamentGold() { return ornamentGold; }
    public int pillBorder() { return pillBorder; }
    public int pillBorderHover() { return pillBorderHover; }
    public int pillBorderSelected() { return pillBorderSelected; }
    public int pillFill() { return pillFill; }
    public int pillFillHover() { return pillFillHover; }
    public int pillFillSelected() { return pillFillSelected; }
    public int pillInnerLight() { return pillInnerLight; }
    public int pillInnerShadow() { return pillInnerShadow; }
    public int tabScrollFill() { return tabScrollFill; }
    public int tabScrollEdge() { return tabScrollEdge; }
    public int tabScrollRoll() { return tabScrollRoll; }
    public int tabScrollText() { return tabScrollText; }
    public int tabScrollHover() { return tabScrollHover; }
    public int tabScrollTextHover() { return tabScrollTextHover; }
    public int tabActiveFill() { return tabActiveFill; }
    public int tabActiveBorder() { return tabActiveBorder; }
    public int sweepOuter() { return sweepOuter; }
    public int sweepCore() { return sweepCore; }

    public boolean isUnlocked(Collection<String> unlocked, int effectiveLives) {
        if (requiredLives <= 0) {
            return true;
        }
        if (effectiveLives >= requiredLives) {
            return true;
        }
        return unlocked != null && !milestoneKey.isEmpty() && unlocked.contains(milestoneKey);
    }

    public static ScrollTheme byId(String id) {
        if (id != null && !id.isEmpty()) {
            for (ScrollTheme t : values()) {
                if (t.id.equals(id)) {
                    return t;
                }
            }
        }
        return GOLD;
    }
}
