package net.baishishu.data;

import java.util.Iterator;
import java.util.List;
import java.util.Objects;

/**
 * 跨世留存的前世因果记录与记忆回响文案（零 MC 依赖）。
 */
public final class KarmaMemory {
    public static final int MAX_FACTIONS = 24;
    public static final int MAX_NPCS = 48;

    public static final String BOND_COMPANION = "dao_companion";
    public static final String BOND_SWORN = "sworn";
    public static final String BOND_ENEMY = "enemy";
    public static final String BOND_FRIEND = "friend";

    private KarmaMemory() {
    }

    public record FactionKarma(long life, String charTitle, String factionId, String factionName, String factionRank) {
        public FactionKarma {
            charTitle = safe(charTitle);
            factionId = safe(factionId);
            factionName = safe(factionName);
            factionRank = safe(factionRank);
        }
    }

    public record NpcKarma(long life, String charTitle, String npcUuid, String npcName, String bondKind) {
        public NpcKarma {
            charTitle = safe(charTitle);
            npcUuid = safe(npcUuid);
            npcName = safe(npcName);
            bondKind = safe(bondKind);
        }
    }

    public static void addFaction(List<FactionKarma> list, FactionKarma entry) {
        if (list == null || entry == null || entry.factionId().isEmpty()) {
            return;
        }
        Iterator<FactionKarma> it = list.iterator();
        while (it.hasNext()) {
            if (Objects.equals(it.next().factionId(), entry.factionId())) {
                it.remove();
            }
        }
        list.add(0, entry);
        while (list.size() > MAX_FACTIONS) {
            list.remove(list.size() - 1);
        }
    }

    public static void addNpc(List<NpcKarma> list, NpcKarma entry) {
        if (list == null || entry == null || entry.npcUuid().isEmpty()) {
            return;
        }
        Iterator<NpcKarma> it = list.iterator();
        while (it.hasNext()) {
            if (Objects.equals(it.next().npcUuid(), entry.npcUuid())) {
                it.remove();
            }
        }
        list.add(0, entry);
        while (list.size() > MAX_NPCS) {
            list.remove(list.size() - 1);
        }
    }

    public static int bondPriority(String kind) {
        if (kind == null) return 0;
        return switch (kind) {
            case BOND_COMPANION -> 4;
            case BOND_SWORN -> 3;
            case BOND_ENEMY -> 2;
            case BOND_FRIEND -> 1;
            default -> 0;
        };
    }

    public static String bondLabel(String kind) {
        if (kind == null) return "故人";
        return switch (kind) {
            case BOND_COMPANION -> "道侣";
            case BOND_SWORN -> "结义";
            case BOND_ENEMY -> "血仇";
            case BOND_FRIEND -> "挚交";
            default -> "故人";
        };
    }

    public static String factionEchoText(FactionKarma k) {
        if (k == null) return "";
        String who = k.charTitle().isEmpty() ? "前世" : "第 " + k.life() + " 世「" + k.charTitle() + "」";
        String role = k.factionRank().isEmpty() ? "曾栖身于" : "曾任「" + k.factionRank() + "」的";
        String name = k.factionName().isEmpty() ? k.factionId() : k.factionName();
        return "§6「百世回响」§e山门依旧，只是旧影难寻——此地乃" + who + role + "「" + name + "」。";
    }

    public static String npcEchoText(NpcKarma k) {
        if (k == null) return "";
        String name = k.npcName().isEmpty() ? "无名故人" : k.npcName();
        String title = k.charTitle().isEmpty() ? "第 " + k.life() + " 世" : "第 " + k.life() + " 世「" + k.charTitle() + "」";
        return switch (k.bondKind()) {
            case BOND_COMPANION -> "§d「百世回响」§f人海重逢，却已换了容颜——眼前的「" + name + "」正是你" + title + "的旧日道侣。";
            case BOND_SWORN -> "§b「百世回响」§f故人迎面走来，却不相识——「" + name + "」曾与你" + title + "八拜结义。";
            case BOND_ENEMY -> "§c「百世回响」§f前世宿怨浮上心头——「" + name + "」乃是你" + title + "的生死血仇。";
            case BOND_FRIEND -> "§a「百世回响」§f似曾相识的眉眼一闪而过——「" + name + "」曾是你" + title + "的挚交故友。";
            default -> "§e「百世回响」§f茫茫五域，竟又遇见" + title + "的故人「" + name + "」。";
        };
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
