package net.baishishu.core;

import net.baishishu.data.KarmaMemory;
import net.baishishu.data.LifeBio;
import net.baishishu.data.LifeRecord;
import net.baishishu.data.PlayerScroll;
import net.baishishu.settle.SettlementEngine;
import net.baishishu.settle.SettlementJournal;
import net.baishishu.settle.SettlementResult;
import net.baishishu.settle.SettlementTransaction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 0.4.0 生平传记、跨世因果与 11.22 {@code LibraryLink} 反射签名离线回归验证。
 */
public final class BiographyAndKarmaTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        testBiographyRules();
        testKarmaMemory();
        testEngineSettlementAndNewLife();
        testLibraryLinkSignaturesOn1122Jar();
        System.out.println("BiographyAndKarmaTest passed (" + checks + " checks)");
    }

    private static void testBiographyRules() {
        LifeRecord full = new LifeRecord();
        full.life = 3;
        full.zhuan = 3;
        full.rank = 2;
        full.reason = SettlementEngine.REASON_LIFESPAN;
        full.signature = Legacies.ZHUANXIU;
        full.challenge = "school_1000";
        full.challengeDone = true;
        full.schoolGain.put("jiandao", 2400.0);
        full.bio.charTitle = "青冥子";
        full.bio.birthDomain = "南疆";
        full.bio.origin = "宗门";
        full.bio.factionId = "tiantishan";
        full.bio.factionName = "天梯山";
        full.bio.factionRank = "长老";

        String epiFull = BiographyRules.generateEpitaph(full);
        check(epiFull.contains("青冥子"), "传记评语应含名号");
        check(epiFull.contains("天梯山 · 长老"), "传记评语应含势力与职阶");
        check(epiFull.contains("三转") && epiFull.contains("剑"), "传记评语应含转数与主修流派");
        check(epiFull.contains("专修之誓"), "传记评语应含特色传承");
        check(epiFull.contains("一门千锤"), "传记评语应含已达成挑战");
        check(epiFull.contains("寿尽而终"), "寿元耗尽应折算为寿尽而终");

        LifeRecord legacy = new LifeRecord();
        legacy.life = 2;
        legacy.zhuan = 2;
        legacy.reason = SettlementEngine.REASON_DEATH_RESET;
        String epiLegacy = BiographyRules.generateEpitaph(legacy);
        check(epiLegacy.contains("二转") && epiLegacy.contains("兵解陨落"),
                "无 11.22 生平时也应生成完整古风评语: " + epiLegacy);

        LifeRecord wanderer = new LifeRecord();
        wanderer.life = 1;
        wanderer.zhuan = 1;
        wanderer.reason = SettlementEngine.REASON_LIFESPAN;
        wanderer.bio.charTitle = "无涯";
        wanderer.bio.birthDomain = "西漠";
        wanderer.bio.origin = "散修";
        String epiWander = BiographyRules.generateEpitaph(wanderer);
        check(epiWander.contains("西漠 · 散修"), "无宗门时应展示地域与出身");
    }

    private static void testKarmaMemory() {
        List<KarmaMemory.FactionKarma> factions = new ArrayList<>();
        KarmaMemory.addFaction(factions, new KarmaMemory.FactionKarma(1, "旧名", "f_a", "古月山寨", "外门弟子"));
        KarmaMemory.addFaction(factions, new KarmaMemory.FactionKarma(2, "新名", "f_a", "古月山寨", "家老"));
        check(factions.size() == 1 && "家老".equals(factions.get(0).factionRank()),
                "同势力因果应按 factionId 去重保留最新");

        for (int i = 0; i < KarmaMemory.MAX_FACTIONS + 10; i++) {
            KarmaMemory.addFaction(factions, new KarmaMemory.FactionKarma(i + 1, "人" + i, "f_" + i, "宗" + i, "弟子"));
        }
        check(factions.size() == KarmaMemory.MAX_FACTIONS, "势力因果应截断至 MAX_FACTIONS");

        List<KarmaMemory.NpcKarma> npcs = new ArrayList<>();
        KarmaMemory.addNpc(npcs, new KarmaMemory.NpcKarma(1, "旧名", "u1", "白凝冰", KarmaMemory.BOND_FRIEND));
        KarmaMemory.addNpc(npcs, new KarmaMemory.NpcKarma(2, "新名", "u1", "白凝冰", KarmaMemory.BOND_COMPANION));
        check(npcs.size() == 1 && KarmaMemory.BOND_COMPANION.equals(npcs.get(0).bondKind()),
                "同 NPC 因果应按 npcUuid 去重保留最新");

        for (int i = 0; i < KarmaMemory.MAX_NPCS + 10; i++) {
            KarmaMemory.addNpc(npcs, new KarmaMemory.NpcKarma(1, "名", "uuid_" + i, "人" + i, KarmaMemory.BOND_SWORN));
        }
        check(npcs.size() == KarmaMemory.MAX_NPCS, "NPC 因果应截断至 MAX_NPCS");

        check(KarmaMemory.bondPriority(KarmaMemory.BOND_COMPANION) > KarmaMemory.bondPriority(KarmaMemory.BOND_SWORN)
                        && KarmaMemory.bondPriority(KarmaMemory.BOND_SWORN) > KarmaMemory.bondPriority(KarmaMemory.BOND_ENEMY)
                        && KarmaMemory.bondPriority(KarmaMemory.BOND_ENEMY) > KarmaMemory.bondPriority(KarmaMemory.BOND_FRIEND),
                "羁绊优先级应满足 道侣 > 结义 > 血仇 > 挚交");

        check(KarmaMemory.factionEchoText(factions.get(0)).contains("百世回响"), "势力回响文案");
        for (String kind : List.of(KarmaMemory.BOND_COMPANION, KarmaMemory.BOND_SWORN,
                KarmaMemory.BOND_ENEMY, KarmaMemory.BOND_FRIEND)) {
            String msg = KarmaMemory.npcEchoText(new KarmaMemory.NpcKarma(1, "韩立", "u", "故人甲", kind));
            check(msg.contains("故人甲") && msg.contains("百世回响"), "NPC 回响文案应含姓名: " + kind);
        }
    }

    private static void testEngineSettlementAndNewLife() throws IOException {
        Path temp = Files.createTempDirectory("baishishu-karma-test-");
        try {
            UUID pid = UUID.randomUUID();
            PlayerScroll scroll = new PlayerScroll(pid);
            scroll.currentBio.charTitle = "韩立";
            scroll.currentBio.birthDomain = "中州";
            scroll.currentBio.origin = "宗门";
            scroll.currentBio.factionId = "luoyun";
            scroll.currentBio.factionName = "落云宗";
            scroll.currentBio.factionRank = "长老";
            scroll.currentBio.fame = 65;
            scroll.currentBio.morality = 20;
            scroll.currentBio.companionCount = 1;
            scroll.lifeGain.put("jiandao", 600.0);
            scroll.karmaFactions.add(new KarmaMemory.FactionKarma(1, "韩立", "luoyun", "落云宗", "长老"));
            scroll.karmaNpcs.add(new KarmaMemory.NpcKarma(1, "韩立", "npc-1", "南宫婉", KarmaMemory.BOND_COMPANION));
            scroll.echoedThisLife.add("faction:luoyun");
            scroll.reshapedThisLife = true;
            scroll.pendingReshapeSync = true;

            final int[] nativeRank = {2};
            final int[] nativeZhuan = {2};
            SettlementEngine engine = new SettlementEngine(
                    new SettlementJournal(temp),
                    new SettlementEngine.Host() {
                        @Override public PlayerScroll scroll(UUID playerId) { return scroll; }
                        @Override public int nativeRank(UUID playerId) { return nativeRank[0]; }
                        @Override public int nativeZhuan(UUID playerId) { return nativeZhuan[0]; }
                        @Override public void markDirty(UUID playerId) {}
                        @Override public void onCompleted(UUID playerId, SettlementResult result, PlayerScroll s) {}
                        @Override public void info(String message) {}
                        @Override public void warn(String message) {}
                        @Override public void error(String message) {}
                    });

            SettlementTransaction tx = engine.captureDeath(pid, SettlementEngine.REASON_LIFESPAN);
            check(tx != null, "捕获死亡快照应成功");
            nativeRank[0] = 0;
            nativeZhuan[0] = 0;
            check(engine.confirmReset(pid, SettlementEngine.REASON_LIFESPAN), "重置后结算应成功");
            check(scroll.life == 2 && scroll.history.size() == 1, "应推进到第 2 世并写入 1 条历史");

            LifeRecord rec = scroll.history.get(0);
            check("韩立".equals(rec.bio.charTitle) && "落云宗".equals(rec.bio.factionName)
                            && rec.bio.companionCount == 1,
                    "LifeRecord.bio 应定格转世前的生平快照");
            check(rec.epitaph.contains("韩立") && rec.epitaph.contains("落云宗 · 长老"),
                    "LifeRecord.epitaph 应自动生成结世评语");

            check(scroll.currentBio.isEmpty(), "新一世应清空 currentBio");
            check(scroll.echoedThisLife.isEmpty(), "新一世应清空本世回响去重集");
            check(!scroll.reshapedThisLife && !scroll.pendingReshapeSync, "新一世应复位重塑标记");
            check(scroll.karmaFactions.size() == 1 && scroll.karmaNpcs.size() == 1,
                    "跨世因果记忆必须在新一世保留");
        } finally {
            try (var walk = Files.walk(temp)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
    }

    private static void testLibraryLinkSignaturesOn1122Jar() throws IOException {
        Path jar1122 = null;
        for (Path cand : List.of(
                Path.of("D:/daima/mcmod/蛊真人本体/guzhenren蛊真人11.22-宗门家族优化.jar"),
                Path.of("D:/cxdownload/guzhenren蛊真人11.22-宗门家族优化.jar"))) {
            if (Files.isRegularFile(cand)) {
                jar1122 = cand;
                break;
            }
        }
        check(jar1122 != null, "应找到本机 11.22 整包用于核对 LibraryLink 反射签名");
        try (ZipFile zip = new ZipFile(jar1122.toFile())) {
            assertClass(zip, "com/guzhenrenlibrary/character/WuyuCharacters.class",
                    List.of(),
                    List.of(
                            "isInWuyuWorld(Lnet/minecraft/server/level/ServerPlayer;)Z",
                            "hasCreated(Lnet/minecraft/world/entity/player/Player;)Z",
                            "profile(Lnet/minecraft/world/entity/player/Player;)Lcom/guzhenrenlibrary/character/CharacterProfile;",
                            "apply(Lnet/minecraft/server/level/ServerPlayer;Lcom/guzhenrenlibrary/character/CharacterProfile;)V"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/character/CharacterProfile.class",
                    List.of("EMPTY"),
                    List.of(
                            "title()Ljava/lang/String;",
                            "gender()Lcom/guzhenrenlibrary/character/CharacterGender;",
                            "birthDomains()Ljava/util/Set;",
                            "origin()Lcom/guzhenrenlibrary/character/CharacterOrigin;"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/character/CharacterGender.class",
                    List.of("NONE"),
                    List.of("chineseName()Ljava/lang/String;"));
            assertEnumClass(zip, "com/guzhenrenlibrary/character/CharacterOrigin.class", List.of("NONE", "WANDERER", "FAMILY_SECT"));
            assertClass(zip, "com/guzhenrenlibrary/wuyu/WuyuLayout$Domain.class",
                    List.of(),
                    List.of("chineseName()Ljava/lang/String;"));
            assertClass(zip, "com/guzhenrenlibrary/character/StandingVariables.class",
                    List.of(),
                    List.of(
                            "read(Lnet/minecraft/server/level/ServerPlayer;)[I",
                            "write(Lnet/minecraft/server/level/ServerPlayer;II)Z"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/identity/IdentityManager.class",
                    List.of(),
                    List.of(
                            "book(Lnet/minecraft/world/entity/player/Player;)Lcom/guzhenrenlibrary/identity/IdentityBook;",
                            "activeId(Lnet/minecraft/world/entity/player/Player;)Ljava/util/UUID;",
                            "create(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lcom/guzhenrenlibrary/character/CharacterGender;Lcom/guzhenrenlibrary/character/CharacterOrigin;)Lcom/guzhenrenlibrary/identity/PlayerIdentity;",
                            "switchTo(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;)Z",
                            "replace(Lnet/minecraft/server/level/ServerPlayer;Lcom/guzhenrenlibrary/identity/PlayerIdentity;)Z",
                            "delete(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;)Z"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/identity/IdentityBook.class",
                    List.of("MAX_IDENTITIES"),
                    List.of(
                            "size()I",
                            "identities()Ljava/util/List;",
                            "active()Lcom/guzhenrenlibrary/identity/PlayerIdentity;",
                            "titleTaken(Ljava/lang/String;Ljava/util/UUID;)Z"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/identity/PlayerIdentity.class",
                    List.of(),
                    List.of(
                            "id()Ljava/util/UUID;",
                            "withGender(Lcom/guzhenrenlibrary/character/CharacterGender;)Lcom/guzhenrenlibrary/identity/PlayerIdentity;",
                            "withOrigin(Lcom/guzhenrenlibrary/character/CharacterOrigin;)Lcom/guzhenrenlibrary/identity/PlayerIdentity;"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/relation/Relations.class",
                    List.of(),
                    List.of(
                            "activeNetwork(Lnet/minecraft/world/entity/player/Player;)Lcom/guzhenrenlibrary/relation/RelationNetwork;",
                            "forgetIdentity(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;)V"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/relation/RelationNetwork.class",
                    List.of(),
                    List.of("entries()Ljava/util/Map;"));
            assertClass(zip, "com/guzhenrenlibrary/relation/NpcRelation.class",
                    List.of(),
                    List.of(
                            "npcId()Ljava/util/UUID;",
                            "displayName()Ljava/lang/String;",
                            "sworn()Z",
                            "daoCompanion()Z",
                            "tier()Lcom/guzhenrenlibrary/npc/FavorTier;"
                    ));
            assertEnumClass(zip, "com/guzhenrenlibrary/npc/FavorTier.class", List.of("ZHIJIAO", "JIAOXIN", "XUECHOU"));
            assertClass(zip, "com/guzhenrenlibrary/faction/FactionTerritory.class",
                    List.of(),
                    List.of(
                            "of(Lnet/minecraft/world/level/Level;)Lcom/guzhenrenlibrary/faction/FactionTerritory;",
                            "playerMemberships(Ljava/util/UUID;)Ljava/util/Map;",
                            "playerRank(Ljava/util/UUID;Lcom/guzhenrenlibrary/faction/FactionDef;)Lcom/guzhenrenlibrary/faction/FactionRank;",
                            "setPlayerRank(Ljava/util/UUID;Lcom/guzhenrenlibrary/faction/FactionDef;Lcom/guzhenrenlibrary/faction/FactionRank;)V",
                            "setPlayerPost(Ljava/util/UUID;Lcom/guzhenrenlibrary/faction/FactionDef;Lcom/guzhenrenlibrary/faction/FactionBuilding;Lcom/guzhenrenlibrary/faction/FactionPost;)V",
                            "playerFactions()Ljava/util/Map;",
                            "dynamicByKey(Ljava/lang/String;)Lcom/guzhenrenlibrary/faction/FactionDef;",
                            "placementOrigin(Lcom/guzhenrenlibrary/faction/FactionDef;)[I",
                            "anchorChunk(Lcom/guzhenrenlibrary/faction/FactionDef;)[I"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/faction/FactionRegistry.class",
                    List.of(),
                    List.of("byKey(Ljava/lang/String;)Lcom/guzhenrenlibrary/faction/FactionDef;"));
            assertClass(zip, "com/guzhenrenlibrary/faction/FactionDef.class",
                    List.of(),
                    List.of(
                            "key()Ljava/lang/String;",
                            "fullName()Ljava/lang/String;",
                            "chineseName()Ljava/lang/String;",
                            "kind()Lcom/guzhenrenlibrary/faction/FactionKind;"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/faction/FactionRank.class",
                    List.of(),
                    List.of(
                            "tier()I",
                            "displayName(Lcom/guzhenrenlibrary/faction/FactionKind;)Ljava/lang/String;"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/faction/FactionSuccession.class",
                    List.of(),
                    List.of(
                            "isRuler(Lcom/guzhenrenlibrary/faction/FactionTerritory;Lcom/guzhenrenlibrary/faction/FactionDef;Ljava/util/UUID;Lcom/guzhenrenlibrary/faction/FactionRank;)Z",
                            "onLeaderDeath(Lnet/minecraft/server/level/ServerLevel;Lcom/guzhenrenlibrary/faction/FactionTerritory;Lcom/guzhenrenlibrary/faction/FactionDef;Lnet/minecraft/server/level/ServerPlayer;)Z"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/identity/FactionIdentityService.class",
                    List.of(),
                    List.of("pushNow(Lnet/minecraft/server/level/ServerPlayer;)V"));
            assertClass(zip, "com/guzhenrenlibrary/faction/crime/FactionCrimeEvents.class",
                    List.of(),
                    List.of("ledgerOf(Lnet/minecraft/server/level/ServerLevel;)Lcom/guzhenrenlibrary/faction/crime/FactionCrimeLedger;"));
            assertClass(zip, "com/guzhenrenlibrary/faction/crime/FactionCrimeLedger.class",
                    List.of(),
                    List.of(
                            "wantedView()Ljava/util/Map;",
                            "pursuitView()Ljava/util/Map;",
                            "playerOfKey(Ljava/lang/String;)Ljava/util/UUID;",
                            "factionOfKey(Ljava/lang/String;)Ljava/lang/String;",
                            "clearWanted(Ljava/util/UUID;Ljava/lang/String;)V"
                    ));
            assertClass(zip, "com/guzhenrenlibrary/faction/crime/FactionPursuitService.class",
                    List.of(),
                    List.of("discardTeam(Lnet/minecraft/server/level/ServerLevel;Lcom/guzhenrenlibrary/faction/crime/FactionCrimeLedger$Pursuit;)V"));
            assertClass(zip, "com/guzhenrenlibrary/network/CharacterNetwork.class",
                    List.of(),
                    List.of("openCreation(Lnet/minecraft/server/level/ServerPlayer;)V"));
        }
    }

    private static ClassNode loadNode(ZipFile zip, String entryName) throws IOException {
        ZipEntry e = zip.getEntry(entryName);
        check(e != null, "11.22 中应存在类: " + entryName);
        byte[] bytes;
        try (var in = zip.getInputStream(e)) {
            bytes = in.readAllBytes();
        }
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return cn;
    }

    private static void assertClass(ZipFile zip, String entryName, List<String> fields, List<String> methods) throws IOException {
        ClassNode cn = loadNode(zip, entryName);
        for (String f : fields) {
            boolean found = false;
            for (FieldNode fn : cn.fields) {
                if (f.equals(fn.name)) { found = true; break; }
            }
            check(found, entryName + " 缺少字段: " + f);
        }
        for (String mSig : methods) {
            boolean found = false;
            for (MethodNode mn : cn.methods) {
                if (mSig.equals(mn.name + mn.desc)) { found = true; break; }
            }
            check(found, entryName + " 缺少方法: " + mSig);
        }
    }

    private static void assertEnumClass(ZipFile zip, String entryName, List<String> constants) throws IOException {
        ClassNode cn = loadNode(zip, entryName);
        check("java/lang/Enum".equals(cn.superName), entryName + " 应继承 java/lang/Enum");
        for (String c : constants) {
            boolean found = false;
            for (FieldNode fn : cn.fields) {
                if (c.equals(fn.name)) { found = true; break; }
            }
            check(found, entryName + " 缺少枚举常量: " + c);
        }
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
        checks++;
    }
}
