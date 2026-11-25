package net.baishishu.core;

import net.baishishu.data.LifeBio;
import net.baishishu.data.LifeRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * 结世评语 / 古风小传生成规则（零 MC 依赖，可供服务端写入与客户端旧记录回退共用）。
 */
public final class BiographyRules {
    private static final String[] ZHUAN_CN = {"凡人", "一转", "二转", "三转", "四转", "五转"};

    private BiographyRules() {
    }

    public static String generateEpitaph(LifeRecord rec) {
        if (rec == null) {
            return "无名一世 · 尘埃落定";
        }
        List<String> parts = new ArrayList<>();
        LifeBio bio = rec.bio;

        if (bio != null && !bio.charTitle.isEmpty()) {
            parts.add(bio.charTitle);
        }

        if (bio != null) {
            String faction = bio.factionLabel();
            if (!faction.isEmpty()) {
                parts.add(faction);
            } else {
                String origin = bio.originSummary();
                if (!origin.isEmpty()) {
                    parts.add(origin);
                }
            }
        }

        String cultivation = buildCultivationPhrase(rec);
        if (!cultivation.isEmpty()) {
            parts.add(cultivation);
        }

        if (parts.isEmpty()) {
            return "第 " + rec.life + " 世 · " + finishVerb(rec.reason);
        }
        return String.join("｜", parts) + "，" + finishVerb(rec.reason);
    }

    private static String buildCultivationPhrase(LifeRecord rec) {
        int z = Math.max(0, Math.min(ZHUAN_CN.length - 1, rec.zhuan));
        String zhuanText = ZHUAN_CN[z];
        String top = rec.topSchool();
        String schoolPrefix = "";
        if (!top.isEmpty()) {
            String name = Schools.nameOf(top);
            if (!name.isEmpty() && !"?".equals(name)) {
                schoolPrefix = name.endsWith("道") ? name.substring(0, name.length() - 1) : name;
            }
        }
        String core = schoolPrefix.isEmpty() ? zhuanText + "蛊修" : zhuanText + schoolPrefix + "修";

        Legacy sig = Legacies.get(rec.signature);
        if (sig != null) {
            core += "·" + sig.name();
        }
        if (rec.challengeDone && rec.challenge != null && !rec.challenge.isEmpty()) {
            Challenge ch = Challenges.get(rec.challenge);
            if (ch != null) {
                core += "·成「" + ch.name() + "」";
            }
        }
        return core;
    }

    private static String finishVerb(String reason) {
        if (reason != null && reason.contains("寿元")) {
            return "寿尽而终";
        }
        if (reason != null && reason.contains("死亡")) {
            return "兵解陨落";
        }
        return (reason == null || reason.isEmpty()) ? "尘埃落定" : reason;
    }
}
