package net.baishishu.data;

import java.util.Objects;

/**
 * 某一世在五域江湖中的生平摘要（零 MC 依赖）。
 * 10.4 / 10.20 或未接入五域库时各字符串为空、数值为 0。
 */
public final class LifeBio {
    public String charTitle = "";
    public String gender = "";
    public String birthDomain = "";
    public String origin = "";
    public String factionId = "";
    public String factionName = "";
    public String factionRank = "";
    public int fame = 0;
    public int morality = 0;
    public int companionCount = 0;
    public int swornCount = 0;
    public int friendCount = 0;
    public int enemyCount = 0;

    public boolean isEmpty() {
        return charTitle.isEmpty()
                && gender.isEmpty()
                && birthDomain.isEmpty()
                && origin.isEmpty()
                && factionId.isEmpty()
                && factionName.isEmpty()
                && factionRank.isEmpty()
                && fame == 0
                && morality == 0
                && companionCount == 0
                && swornCount == 0
                && friendCount == 0
                && enemyCount == 0;
    }

    public LifeBio copy() {
        LifeBio c = new LifeBio();
        c.charTitle = nonNull(charTitle);
        c.gender = nonNull(gender);
        c.birthDomain = nonNull(birthDomain);
        c.origin = nonNull(origin);
        c.factionId = nonNull(factionId);
        c.factionName = nonNull(factionName);
        c.factionRank = nonNull(factionRank);
        c.fame = fame;
        c.morality = morality;
        c.companionCount = companionCount;
        c.swornCount = swornCount;
        c.friendCount = friendCount;
        c.enemyCount = enemyCount;
        return c;
    }

    public void copyFrom(LifeBio other) {
        if (other == null) {
            clear();
            return;
        }
        this.charTitle = nonNull(other.charTitle);
        this.gender = nonNull(other.gender);
        this.birthDomain = nonNull(other.birthDomain);
        this.origin = nonNull(other.origin);
        this.factionId = nonNull(other.factionId);
        this.factionName = nonNull(other.factionName);
        this.factionRank = nonNull(other.factionRank);
        this.fame = other.fame;
        this.morality = other.morality;
        this.companionCount = other.companionCount;
        this.swornCount = other.swornCount;
        this.friendCount = other.friendCount;
        this.enemyCount = other.enemyCount;
    }

    public void clear() {
        charTitle = "";
        gender = "";
        birthDomain = "";
        origin = "";
        factionId = "";
        factionName = "";
        factionRank = "";
        fame = 0;
        morality = 0;
        companionCount = 0;
        swornCount = 0;
        friendCount = 0;
        enemyCount = 0;
    }

    public String factionLabel() {
        if (factionName.isEmpty()) return "";
        return factionRank.isEmpty() ? factionName : factionName + " · " + factionRank;
    }

    public String originSummary() {
        if (birthDomain.isEmpty()) return origin;
        if (origin.isEmpty()) return birthDomain;
        return birthDomain + " · " + origin;
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LifeBio other)) return false;
        return fame == other.fame
                && morality == other.morality
                && companionCount == other.companionCount
                && swornCount == other.swornCount
                && friendCount == other.friendCount
                && enemyCount == other.enemyCount
                && Objects.equals(charTitle, other.charTitle)
                && Objects.equals(gender, other.gender)
                && Objects.equals(birthDomain, other.birthDomain)
                && Objects.equals(origin, other.origin)
                && Objects.equals(factionId, other.factionId)
                && Objects.equals(factionName, other.factionName)
                && Objects.equals(factionRank, other.factionRank);
    }

    @Override
    public int hashCode() {
        return Objects.hash(charTitle, gender, birthDomain, origin,
                factionId, factionName, factionRank,
                fame, morality, companionCount, swornCount, friendCount, enemyCount);
    }
}
