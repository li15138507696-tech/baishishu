package net.baishishu.data;

import net.baishishu.core.ScrollTheme;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Map;
import java.util.UUID;

/** 世界级存档：UUID → 档案。与实体解绑，下线/死亡/换维度都不丢。 */
public final class ScrollStore extends SavedData {
    public static final String NAME = "baishishu_scrolls";
    private final Map<UUID, PlayerScroll> scrolls = new java.util.LinkedHashMap<>();

    public static ScrollStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ScrollStore::new, ScrollStore::load, null), NAME);
    }

    public PlayerScroll getOrCreate(UUID id) {
        PlayerScroll s = scrolls.get(id);
        if (s == null) {
            s = new PlayerScroll(id);
            scrolls.put(id, s);
            setDirty();
        }
        return s;
    }

    public PlayerScroll peek(UUID id) {
        return scrolls.get(id);
    }

    public Map<UUID, PlayerScroll> all() {
        return scrolls;
    }

    @Override
    public CompoundTag save(CompoundTag root, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (PlayerScroll s : scrolls.values()) {
            list.add(writeScroll(s));
        }
        root.put("scrolls", list);
        root.putInt("schema", PlayerScroll.SCHEMA);
        return root;
    }

    private static ScrollStore load(CompoundTag root, HolderLookup.Provider provider) {
        ScrollStore store = new ScrollStore();
        ListTag list = root.getList("scrolls", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            PlayerScroll s = readScroll(list.getCompound(i));
            if (s != null && s.owner != null) {
                store.scrolls.put(s.owner, s);
            }
        }
        return store;
    }

    private static CompoundTag writeScroll(PlayerScroll s) {
        CompoundTag t = new CompoundTag();
        t.putInt("schema", s.schema);
        t.putUUID("owner", s.owner);
        t.putLong("life", s.life);
        t.putInt("merit", s.merit);
        t.putInt("ownedPoints", s.ownedPoints);
        t.putBoolean("pointsMigrated", s.pointsMigrated);
        t.put("pointAllocation", intMapTag(s.pointAllocation));
        t.putDouble("energyFloor", s.energyFloor);
        t.putDouble("thoughtFloor", s.thoughtFloor);
        t.putString("signature", s.signature);
        t.putString("challenge", s.challenge);
        t.putBoolean("configLocked", s.configLocked);
        t.putBoolean("supplyClaimed", s.supplyClaimed);
        t.putBoolean("challengeDone", s.challengeDone);
        t.putBoolean("baselineDone", s.baselineDone);
        t.putInt("baselineRank", s.baselineRank);
        t.putInt("bestRank", s.bestRank);
        t.putInt("bestZhuan", s.bestZhuan);
        t.putDouble("snapshotGlobalMult", s.snapshotGlobalMult);
        t.putString("pendingId", s.pendingId);
        t.putString("pendingStatus", s.pendingStatus);
        t.putLong("pendingStartedAt", s.pendingStartedAt);
        t.putString("pendingReason", s.pendingReason);
        t.putString("pendingSummary", s.pendingSummary);
        t.put("settledTransactions", strList(s.settledTransactions));
        t.putString("activeTransactionId", s.activeTransactionId);
        t.put("unlocked", strList(s.unlocked));
        t.put("basics", strList(s.basics));
        t.put("mainSchools", strList(s.mainSchools));
        t.put("meritPaid", strList(s.meritPaid));
        t.put("biomes", strList(s.biomes));
        t.put("mobTypes", strList(s.mobTypes));
        t.put("pendingItems", strList(s.pendingItems));
        t.put("snapshotMult", mapTag(s.snapshotMult));
        t.put("lifeGain", mapTag(s.lifeGain));
        t.put("linkProgress", intMapTag(s.linkProgress));
        if (!s.currentBio.isEmpty()) {
            t.put("currentBio", writeBio(s.currentBio));
        }
        if (!s.karmaFactions.isEmpty()) {
            ListTag kf = new ListTag();
            for (KarmaMemory.FactionKarma k : s.karmaFactions) {
                CompoundTag c = new CompoundTag();
                c.putLong("life", k.life());
                c.putString("charTitle", k.charTitle());
                c.putString("factionId", k.factionId());
                c.putString("factionName", k.factionName());
                c.putString("factionRank", k.factionRank());
                kf.add(c);
            }
            t.put("karmaFactions", kf);
        }
        if (!s.karmaNpcs.isEmpty()) {
            ListTag kn = new ListTag();
            for (KarmaMemory.NpcKarma k : s.karmaNpcs) {
                CompoundTag c = new CompoundTag();
                c.putLong("life", k.life());
                c.putString("charTitle", k.charTitle());
                c.putString("npcUuid", k.npcUuid());
                c.putString("npcName", k.npcName());
                c.putString("bondKind", k.bondKind());
                kn.add(c);
            }
            t.put("karmaNpcs", kn);
        }
        if (!s.echoedThisLife.isEmpty()) {
            t.put("echoedThisLife", strList(s.echoedThisLife));
        }
        if (s.reshapedThisLife) {
            t.putBoolean("reshapedThisLife", true);
        }
        if (s.pendingReshapeSync) {
            t.putBoolean("pendingReshapeSync", true);
        }
        t.putString("scrollTheme", s.scrollTheme == null || s.scrollTheme.isEmpty()
                ? ScrollTheme.GOLD.id() : s.scrollTheme);
        if (!s.visitedDomains.isEmpty()) {
            t.put("visitedDomains", strList(s.visitedDomains));
        }
        if (s.canyiSchool != null && !s.canyiSchool.isEmpty()) {
            t.putString("canyiSchool", s.canyiSchool);
        }
        if (s.canyiBonus > 0) {
            t.putDouble("canyiBonus", s.canyiBonus);
        }
        if (s.guyinBroken) {
            t.putBoolean("guyinBroken", true);
        }
        if (s.mingwangGranted) {
            t.putBoolean("mingwangGranted", true);
        }
        if (s.yucaiGranted) {
            t.putBoolean("yucaiGranted", true);
        }
        if (s.baselineFactionTier > 0) {
            t.putInt("baselineFactionTier", s.baselineFactionTier);
        }
        if (s.baselineLeaderOrFounder) {
            t.putBoolean("baselineLeaderOrFounder", true);
        }
        if (s.baselineBonds > 0) {
            t.putInt("baselineBonds", s.baselineBonds);
        }
        if (s.baselineStanding > 0) {
            t.putInt("baselineStanding", s.baselineStanding);
        }
        ListTag hist = new ListTag();
        for (LifeRecord r : s.history) {
            hist.add(writeRecord(r));
        }
        t.put("history", hist);
        return t;
    }

    private static PlayerScroll readScroll(CompoundTag t) {
        if (!t.hasUUID("owner")) {
            return null;
        }
        PlayerScroll s = new PlayerScroll(t.getUUID("owner"));
        // 读「写进存档的那个 schema」，不要一律当成当前版本：
        // 0.3.2 及更早的存档缺字段，必须能被识别出来走迁移（Schema 3 → 4）。
        int stored = t.contains("schema") ? t.getInt("schema") : 0;
        s.schema = stored > 0 ? stored : 1;
        s.life = Math.max(1L, t.getLong("life"));
        s.merit = t.getInt("merit");
        s.ownedPoints = Math.max(0, t.getInt("ownedPoints"));
        s.pointsMigrated = t.getBoolean("pointsMigrated");
        readIntMap(t, "pointAllocation", s.pointAllocation);
        s.energyFloor = t.getDouble("energyFloor");
        s.thoughtFloor = t.getDouble("thoughtFloor");
        s.signature = t.getString("signature");
        s.challenge = t.getString("challenge");
        s.configLocked = t.getBoolean("configLocked");
        s.supplyClaimed = t.getBoolean("supplyClaimed");
        s.challengeDone = t.getBoolean("challengeDone");
        s.baselineDone = t.getBoolean("baselineDone");
        s.baselineRank = t.getInt("baselineRank");
        s.bestRank = t.getInt("bestRank");
        s.bestZhuan = t.getInt("bestZhuan");
        s.snapshotGlobalMult = t.contains("snapshotGlobalMult") ? t.getDouble("snapshotGlobalMult") : 1.0;
        s.pendingId = t.getString("pendingId");
        s.pendingStatus = t.getString("pendingStatus");
        s.pendingStartedAt = t.getLong("pendingStartedAt");
        s.pendingReason = t.getString("pendingReason");
        s.pendingSummary = t.getString("pendingSummary");
        readStrList(t, "settledTransactions", s.settledTransactions);
        s.activeTransactionId = t.getString("activeTransactionId");
        readStrList(t, "unlocked", s.unlocked);
        readStrList(t, "basics", s.basics);
        readStrList(t, "mainSchools", s.mainSchools);
        readStrList(t, "meritPaid", s.meritPaid);
        readStrList(t, "biomes", s.biomes);
        readStrList(t, "mobTypes", s.mobTypes);
        readStrList(t, "pendingItems", s.pendingItems);
        readMap(t, "snapshotMult", s.snapshotMult);
        readMap(t, "lifeGain", s.lifeGain);
        readIntMap(t, "linkProgress", s.linkProgress);
        if (t.contains("currentBio", Tag.TAG_COMPOUND)) {
            s.currentBio.copyFrom(readBio(t.getCompound("currentBio")));
        }
        ListTag kf = t.getList("karmaFactions", Tag.TAG_COMPOUND);
        for (int i = 0; i < kf.size(); i++) {
            CompoundTag c = kf.getCompound(i);
            s.karmaFactions.add(new KarmaMemory.FactionKarma(
                    c.getLong("life"),
                    c.getString("charTitle"),
                    c.getString("factionId"),
                    c.getString("factionName"),
                    c.getString("factionRank")
            ));
        }
        ListTag kn = t.getList("karmaNpcs", Tag.TAG_COMPOUND);
        for (int i = 0; i < kn.size(); i++) {
            CompoundTag c = kn.getCompound(i);
            s.karmaNpcs.add(new KarmaMemory.NpcKarma(
                    c.getLong("life"),
                    c.getString("charTitle"),
                    c.getString("npcUuid"),
                    c.getString("npcName"),
                    c.getString("bondKind")
            ));
        }
        readStrList(t, "echoedThisLife", s.echoedThisLife);
        s.reshapedThisLife = t.getBoolean("reshapedThisLife");
        s.pendingReshapeSync = t.getBoolean("pendingReshapeSync");
        s.scrollTheme = ScrollTheme.byId(t.getString("scrollTheme")).id();
        readStrList(t, "visitedDomains", s.visitedDomains);
        s.canyiSchool = t.getString("canyiSchool");
        s.canyiBonus = t.getDouble("canyiBonus");
        s.guyinBroken = t.getBoolean("guyinBroken");
        s.mingwangGranted = t.getBoolean("mingwangGranted");
        s.yucaiGranted = t.getBoolean("yucaiGranted");
        s.baselineFactionTier = t.getInt("baselineFactionTier");
        s.baselineLeaderOrFounder = t.getBoolean("baselineLeaderOrFounder");
        s.baselineBonds = t.getInt("baselineBonds");
        s.baselineStanding = t.getInt("baselineStanding");
        ListTag hist = t.getList("history", Tag.TAG_COMPOUND);
        for (int i = 0; i < hist.size(); i++) {
            s.history.add(readRecord(hist.getCompound(i)));
        }
        // Schema 3 → 4：迁移判定在 ScrollMigration（零 MC 依赖，可离线单测）。
        // 迁移前的原始 NBT 先留档，等世界目录可用时（ServerStartedEvent）写成备份文件。
        ScrollMigration.Outcome outcome = ScrollMigration.migrate(s, stored);
        if (outcome != ScrollMigration.Outcome.UNCHANGED) {
            LEGACY_BACKUP.put(s.owner, t.copy());
            if (!ScrollMigration.verifySettled(s)) {
                net.baishishu.BaishishuMod.LOG.warn(
                        "百世书：{} 的旧 SETTLED 凭据与历史对不上（世={}，历史 {} 条），只记录不改动",
                        s.owner, s.life, s.history.size());
            }
        }
        return s;
    }

    // ------------------------------------------------------------------ 迁移留档

    /** 迁移前的原始档案（UUID → 旧 NBT），只在内存里暂存到世界目录可用为止。 */
    private static final Map<UUID, CompoundTag> LEGACY_BACKUP = new java.util.LinkedHashMap<>();

    public static boolean hasLegacyBackup() {
        return !LEGACY_BACKUP.isEmpty();
    }

    /**
     * 把迁移前的原始档案写成备份文件（{@code <world>/baishishu_backup/v3-scrolls-<ts>.dat}）。
     *
     * @return 备份了几个玩家；0 表示没有需要备份的
     */
    public static int writeLegacyBackup(MinecraftServer server) {
        if (LEGACY_BACKUP.isEmpty()) {
            return 0;
        }
        int count = LEGACY_BACKUP.size();
        try {
            CompoundTag root = new CompoundTag();
            ListTag list = new ListTag();
            for (Map.Entry<UUID, CompoundTag> e : LEGACY_BACKUP.entrySet()) {
                CompoundTag c = e.getValue().copy();
                c.putUUID("owner", e.getKey());
                list.add(c);
            }
            root.put("players", list);
            root.putInt("fromSchema", 3);
            root.putInt("toSchema", PlayerScroll.SCHEMA);
            root.putString("note", "百世书 0.3.2 → 0.3.3 迁移前的原始档案备份（勿删，用于人工回滚）");
            root.putLong("createdAt", System.currentTimeMillis());
            java.nio.file.Path dir = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("baishishu_backup");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Path file = dir.resolve("v3-scrolls-" + System.currentTimeMillis() + ".dat");
            NbtIo.writeCompressed(root, file);
            net.baishishu.BaishishuMod.LOG.info("百世书：已备份 {} 个迁移前档案 → {}", count, file);
        } catch (Exception e) {
            net.baishishu.BaishishuMod.LOG.error("百世书：迁移备份写入失败（迁移结果已生效，请人工留档）—— {}",
                    e.toString());
            return 0;
        }
        LEGACY_BACKUP.clear();
        return count;
    }

    private static CompoundTag writeRecord(LifeRecord r) {
        CompoundTag t = new CompoundTag();
        t.putLong("life", r.life);
        t.putString("reason", r.reason);
        t.putInt("rank", r.rank);
        t.putInt("zhuan", r.zhuan);
        t.putInt("meritTotal", r.meritTotal);
        t.putString("challenge", r.challenge);
        t.putBoolean("challengeDone", r.challengeDone);
        t.putString("signature", r.signature);
        t.putString("basics", r.basics);
        t.put("pointAllocation", intMapTag(r.pointAllocation));
        t.putLong("settledAt", r.settledAt);
        t.put("schoolGain", mapTag(r.schoolGain));
        ListTag m = new ListTag();
        for (Map.Entry<String, Integer> e : r.merit.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("k", e.getKey());
            c.putInt("v", e.getValue());
            m.add(c);
        }
        t.put("merit", m);
        if (r.bio != null && !r.bio.isEmpty()) {
            t.put("bio", writeBio(r.bio));
        }
        if (r.epitaph != null && !r.epitaph.isEmpty()) {
            t.putString("epitaph", r.epitaph);
        }
        return t;
    }

    private static LifeRecord readRecord(CompoundTag t) {
        LifeRecord r = new LifeRecord();
        r.life = t.getLong("life");
        r.reason = t.getString("reason");
        r.rank = t.getInt("rank");
        r.zhuan = t.getInt("zhuan");
        r.meritTotal = t.getInt("meritTotal");
        r.challenge = t.getString("challenge");
        r.challengeDone = t.getBoolean("challengeDone");
        r.signature = t.getString("signature");
        r.basics = t.getString("basics");
        readIntMap(t, "pointAllocation", r.pointAllocation);
        r.settledAt = t.getLong("settledAt");
        readMap(t, "schoolGain", r.schoolGain);
        ListTag m = t.getList("merit", Tag.TAG_COMPOUND);
        for (int i = 0; i < m.size(); i++) {
            CompoundTag c = m.getCompound(i);
            r.merit.put(c.getString("k"), c.getInt("v"));
        }
        if (t.contains("bio", Tag.TAG_COMPOUND)) {
            r.bio = readBio(t.getCompound("bio"));
        }
        r.epitaph = t.getString("epitaph");
        return r;
    }

    public static CompoundTag writeBio(LifeBio bio) {
        CompoundTag t = new CompoundTag();
        if (bio == null) return t;
        t.putString("charTitle", bio.charTitle);
        t.putString("gender", bio.gender);
        t.putString("birthDomain", bio.birthDomain);
        t.putString("origin", bio.origin);
        t.putString("factionId", bio.factionId);
        t.putString("factionName", bio.factionName);
        t.putString("factionRank", bio.factionRank);
        t.putInt("fame", bio.fame);
        t.putInt("morality", bio.morality);
        t.putInt("companionCount", bio.companionCount);
        t.putInt("swornCount", bio.swornCount);
        t.putInt("friendCount", bio.friendCount);
        t.putInt("enemyCount", bio.enemyCount);
        return t;
    }

    public static LifeBio readBio(CompoundTag t) {
        LifeBio bio = new LifeBio();
        if (t == null) return bio;
        bio.charTitle = t.getString("charTitle");
        bio.gender = t.getString("gender");
        bio.birthDomain = t.getString("birthDomain");
        bio.origin = t.getString("origin");
        bio.factionId = t.getString("factionId");
        bio.factionName = t.getString("factionName");
        bio.factionRank = t.getString("factionRank");
        bio.fame = t.getInt("fame");
        bio.morality = t.getInt("morality");
        bio.companionCount = t.getInt("companionCount");
        bio.swornCount = t.getInt("swornCount");
        bio.friendCount = t.getInt("friendCount");
        bio.enemyCount = t.getInt("enemyCount");
        return bio;
    }

    private static ListTag strList(java.util.Collection<String> in) {
        ListTag l = new ListTag();
        for (String s : in) {
            l.add(net.minecraft.nbt.StringTag.valueOf(s));
        }
        return l;
    }

    private static void readStrList(CompoundTag t, String key, java.util.Collection<String> out) {
        ListTag l = t.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            out.add(l.getString(i));
        }
    }

    private static CompoundTag mapTag(Map<String, Double> map) {
        CompoundTag t = new CompoundTag();
        for (Map.Entry<String, Double> e : map.entrySet()) {
            t.putDouble(e.getKey(), e.getValue());
        }
        return t;
    }

    private static void readMap(CompoundTag t, String key, Map<String, Double> out) {
        CompoundTag m = t.getCompound(key);
        for (String k : m.getAllKeys()) {
            out.put(k, m.getDouble(k));
        }
    }

    private static CompoundTag intMapTag(Map<String, Integer> map) {
        CompoundTag t = new CompoundTag();
        for (var e : map.entrySet()) t.putInt(e.getKey(), e.getValue());
        return t;
    }

    private static void readIntMap(CompoundTag t, String key, Map<String, Integer> out) {
        CompoundTag m = t.getCompound(key);
        for (String id : m.getAllKeys()) out.put(id, m.getInt(id));
    }
}
