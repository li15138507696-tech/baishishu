package net.baishishu.compat;

import net.baishishu.BaishishuMod;
import net.baishishu.data.KarmaMemory;
import net.baishishu.data.LifeBio;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 蛊真人外层五域/宗门/身份库（{@code guzhenren_library} 11.22）反射适配层。
 *
 * <p>不把外部类型写进公开签名：在 10.4 / 10.20 或未启用五域角色系统时安全静默降级。
 */
public final class LibraryLink {
    private static final String MOD_ID = "guzhenren_library";
    private static final String[] RESHAPE_PLACEHOLDER_TITLES = {
            "新魂", "初生", "流光", "微尘", "过客", "行者", "清风", "明月", "云游"
    };

    private static volatile boolean initialized;
    private static volatile boolean ok;

    // character & wuyu
    private static Method wuyuIsInWuyuWorld;
    private static Method wuyuHasCreated;
    private static Method wuyuProfile;
    private static Method wuyuApply;
    private static Object profileEmpty;
    private static Method profileTitle;
    private static Method profileGender;
    private static Method profileBirthDomains;
    private static Method profileOrigin;
    private static Object genderNone;
    private static Method genderChineseName;
    private static Object originNone;
    private static Method originName;
    private static Method domainChineseName;
    private static Method domainEnumName;
    private static Method wuyuDomainAtBent;

    // economy
    private static Method yuanshiCredit;
    private static Method creditResultCredited;
    private static Method creditResultPending;
    private static Method creditResultDuplicate;
    private static Method creditResultMessage;

    // standing
    private static Method standingRead;
    private static Method standingWrite;

    // identity & relations
    private static Method identityBookOf;
    private static Method identityActiveId;
    private static Method identityCreate;
    private static Method identitySwitchTo;
    private static Method identityReplace;
    private static Method identityDelete;
    private static int identityBookMax = 8;
    private static Method identityBookSize;
    private static Method identityBookIdentities;
    private static Method identityBookActive;
    private static Method identityBookTitleTaken;
    private static Method playerIdentityId;
    private static Method playerIdentityWithGender;
    private static Method playerIdentityWithOrigin;

    private static Method relationsActiveNetwork;
    private static Method relationsForgetIdentity;
    private static Method relationNetworkEntries;
    private static Method npcRelNpcId;
    private static Method npcRelDisplayName;
    private static Method npcRelSworn;
    private static Method npcRelDaoCompanion;
    private static Method npcRelTier;
    private static Method favorTierName;

    // faction & crime
    private static Method factionTerritoryOf;
    private static Method factionPlayerMemberships;
    private static Method factionPlayerRank;
    private static Method factionSetPlayerRank;
    private static Method factionSetPlayerPost;
    private static Method factionPlayerFactions;
    private static Method factionDynamicByKey;
    private static Method factionPlacementOrigin;
    private static Method factionAnchorChunk;
    private static Method factionRegistryByKey;
    private static Method factionDefKey;
    private static Method factionDefFullName;
    private static Method factionDefChineseName;
    private static Method factionDefKind;
    private static Method factionRankTier;
    private static Method factionRankDisplayName;
    private static Method factionRankIsElder;
    private static Method factionRankIsLeader;
    private static Method factionIsRuler;
    private static Method factionOnLeaderDeath;
    private static Method factionIdentityPushNow;

    private static Method crimeLedgerOf;
    private static Method crimeWantedView;
    private static Method crimePursuitView;
    private static Method crimePlayerOfKey;
    private static Method crimeFactionOfKey;
    private static Method crimeClearWanted;
    private static Method crimeDiscardTeam;

    private static Method characterOpenCreation;

    private LibraryLink() {
    }

    public record ReshapeResult(boolean ok, String summary) {
    }

    public record FactionStatus(boolean inAnyFaction, int highestTier,
                                boolean elderOrAbove, boolean leaderOrFounder) {
        public static final FactionStatus EMPTY = new FactionStatus(false, 0, false, false);
    }

    public record CreditOutcome(boolean ok, int credited, int pending,
                                boolean duplicate, String message) {
        public static final CreditOutcome FAILED = new CreditOutcome(false, 0, 0, false, "");
    }

    public static boolean available() {
        ensureInit();
        return ok;
    }

    private static synchronized void ensureInit() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            if (!ModList.get().isLoaded(MOD_ID)) {
                return;
            }
            Class<?> wuyuChars = Class.forName("com.guzhenrenlibrary.character.WuyuCharacters");
            Class<?> charProfile = Class.forName("com.guzhenrenlibrary.character.CharacterProfile");
            Class<?> charGender = Class.forName("com.guzhenrenlibrary.character.CharacterGender");
            Class<?> charOrigin = Class.forName("com.guzhenrenlibrary.character.CharacterOrigin");
            Class<?> layoutCls = Class.forName("com.guzhenrenlibrary.wuyu.WuyuLayout");
            Class<?> domainCls = Class.forName("com.guzhenrenlibrary.wuyu.WuyuLayout$Domain");
            Class<?> standingCls = Class.forName("com.guzhenrenlibrary.character.StandingVariables");
            Class<?> walletCls = Class.forName("com.guzhenrenlibrary.economy.YuanShiWallet");
            Class<?> creditResCls = Class.forName("com.guzhenrenlibrary.economy.YuanShiWallet$CreditResult");

            wuyuIsInWuyuWorld = wuyuChars.getMethod("isInWuyuWorld", ServerPlayer.class);
            wuyuHasCreated = wuyuChars.getMethod("hasCreated", Player.class);
            wuyuProfile = wuyuChars.getMethod("profile", Player.class);
            wuyuApply = wuyuChars.getMethod("apply", ServerPlayer.class, charProfile);
            Field emptyField = charProfile.getField("EMPTY");
            profileEmpty = emptyField.get(null);
            profileTitle = charProfile.getMethod("title");
            profileGender = charProfile.getMethod("gender");
            profileBirthDomains = charProfile.getMethod("birthDomains");
            profileOrigin = charProfile.getMethod("origin");

            genderNone = charGender.getField("NONE").get(null);
            genderChineseName = charGender.getMethod("chineseName");
            originNone = charOrigin.getField("NONE").get(null);
            originName = charOrigin.getMethod("name");
            domainChineseName = domainCls.getMethod("chineseName");
            domainEnumName = domainCls.getMethod("name");
            wuyuDomainAtBent = layoutCls.getMethod("domainAtBent", int.class, int.class);

            standingRead = standingCls.getMethod("read", ServerPlayer.class);
            standingWrite = standingCls.getMethod("write", ServerPlayer.class, int.class, int.class);

            yuanshiCredit = walletCls.getMethod("credit", ServerPlayer.class, int.class, String.class);
            creditResultCredited = creditResCls.getMethod("credited");
            creditResultPending = creditResCls.getMethod("pending");
            creditResultDuplicate = creditResCls.getMethod("duplicate");
            creditResultMessage = creditResCls.getMethod("message");

            Class<?> idMgr = Class.forName("com.guzhenrenlibrary.identity.IdentityManager");
            Class<?> idBook = Class.forName("com.guzhenrenlibrary.identity.IdentityBook");
            Class<?> pId = Class.forName("com.guzhenrenlibrary.identity.PlayerIdentity");
            identityBookOf = idMgr.getMethod("book", Player.class);
            identityActiveId = idMgr.getMethod("activeId", Player.class);
            identityCreate = idMgr.getMethod("create", ServerPlayer.class, String.class, charGender, charOrigin);
            identitySwitchTo = idMgr.getMethod("switchTo", ServerPlayer.class, UUID.class);
            identityReplace = idMgr.getMethod("replace", ServerPlayer.class, pId);
            identityDelete = idMgr.getMethod("delete", ServerPlayer.class, UUID.class);
            identityBookMax = idBook.getField("MAX_IDENTITIES").getInt(null);
            identityBookSize = idBook.getMethod("size");
            identityBookIdentities = idBook.getMethod("identities");
            identityBookActive = idBook.getMethod("active");
            identityBookTitleTaken = idBook.getMethod("titleTaken", String.class, UUID.class);
            playerIdentityId = pId.getMethod("id");
            playerIdentityWithGender = pId.getMethod("withGender", charGender);
            playerIdentityWithOrigin = pId.getMethod("withOrigin", charOrigin);

            Class<?> rels = Class.forName("com.guzhenrenlibrary.relation.Relations");
            Class<?> relNet = Class.forName("com.guzhenrenlibrary.relation.RelationNetwork");
            Class<?> npcRel = Class.forName("com.guzhenrenlibrary.relation.NpcRelation");
            Class<?> favorTier = Class.forName("com.guzhenrenlibrary.npc.FavorTier");
            relationsActiveNetwork = rels.getMethod("activeNetwork", Player.class);
            relationsForgetIdentity = rels.getMethod("forgetIdentity", ServerPlayer.class, UUID.class);
            relationNetworkEntries = relNet.getMethod("entries");
            npcRelNpcId = npcRel.getMethod("npcId");
            npcRelDisplayName = npcRel.getMethod("displayName");
            npcRelSworn = npcRel.getMethod("sworn");
            npcRelDaoCompanion = npcRel.getMethod("daoCompanion");
            npcRelTier = npcRel.getMethod("tier");
            favorTierName = favorTier.getMethod("name");

            Class<?> fTerr = Class.forName("com.guzhenrenlibrary.faction.FactionTerritory");
            Class<?> fReg = Class.forName("com.guzhenrenlibrary.faction.FactionRegistry");
            Class<?> fDef = Class.forName("com.guzhenrenlibrary.faction.FactionDef");
            Class<?> fKind = Class.forName("com.guzhenrenlibrary.faction.FactionKind");
            Class<?> fRank = Class.forName("com.guzhenrenlibrary.faction.FactionRank");
            Class<?> fBuild = Class.forName("com.guzhenrenlibrary.faction.FactionBuilding");
            Class<?> fPost = Class.forName("com.guzhenrenlibrary.faction.FactionPost");
            Class<?> fSucc = Class.forName("com.guzhenrenlibrary.faction.FactionSuccession");
            Class<?> fIdSvc = Class.forName("com.guzhenrenlibrary.identity.FactionIdentityService");
            factionTerritoryOf = fTerr.getMethod("of", Level.class);
            factionPlayerMemberships = fTerr.getMethod("playerMemberships", UUID.class);
            factionPlayerRank = fTerr.getMethod("playerRank", UUID.class, fDef);
            factionSetPlayerRank = fTerr.getMethod("setPlayerRank", UUID.class, fDef, fRank);
            factionSetPlayerPost = fTerr.getMethod("setPlayerPost", UUID.class, fDef, fBuild, fPost);
            factionPlayerFactions = fTerr.getMethod("playerFactions");
            factionDynamicByKey = fTerr.getMethod("dynamicByKey", String.class);
            factionPlacementOrigin = fTerr.getMethod("placementOrigin", fDef);
            factionAnchorChunk = fTerr.getMethod("anchorChunk", fDef);
            factionRegistryByKey = fReg.getMethod("byKey", String.class);
            factionDefKey = fDef.getMethod("key");
            factionDefFullName = fDef.getMethod("fullName");
            factionDefChineseName = fDef.getMethod("chineseName");
            factionDefKind = fDef.getMethod("kind");
            factionRankTier = fRank.getMethod("tier");
            factionRankDisplayName = fRank.getMethod("displayName", fKind);
            factionRankIsElder = fRank.getMethod("isElder");
            factionRankIsLeader = fRank.getMethod("isLeader");
            factionIsRuler = fSucc.getMethod("isRuler", fTerr, fDef, UUID.class, fRank);
            factionOnLeaderDeath = fSucc.getMethod("onLeaderDeath", ServerLevel.class, fTerr, fDef, ServerPlayer.class);
            factionIdentityPushNow = fIdSvc.getMethod("pushNow", ServerPlayer.class);

            Class<?> crimeEvents = Class.forName("com.guzhenrenlibrary.faction.crime.FactionCrimeEvents");
            Class<?> crimeLedger = Class.forName("com.guzhenrenlibrary.faction.crime.FactionCrimeLedger");
            Class<?> pursuitCls = Class.forName("com.guzhenrenlibrary.faction.crime.FactionCrimeLedger$Pursuit");
            Class<?> pursuitSvc = Class.forName("com.guzhenrenlibrary.faction.crime.FactionPursuitService");
            crimeLedgerOf = crimeEvents.getMethod("ledgerOf", ServerLevel.class);
            crimeWantedView = crimeLedger.getMethod("wantedView");
            crimePursuitView = crimeLedger.getMethod("pursuitView");
            crimePlayerOfKey = crimeLedger.getMethod("playerOfKey", String.class);
            crimeFactionOfKey = crimeLedger.getMethod("factionOfKey", String.class);
            crimeClearWanted = crimeLedger.getMethod("clearWanted", UUID.class, String.class);
            crimeDiscardTeam = pursuitSvc.getMethod("discardTeam", ServerLevel.class, pursuitCls);

            Class<?> charNet = Class.forName("com.guzhenrenlibrary.network.CharacterNetwork");
            characterOpenCreation = charNet.getMethod("openCreation", ServerPlayer.class);

            ok = true;
        } catch (Throwable t) {
            ok = false;
            BaishishuMod.LOG.info("百世书：guzhenren_library 适配未启用（{}）", t.toString());
        }
    }

    public static boolean canReshape(ServerPlayer player) {
        if (player == null || !available()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(wuyuIsInWuyuWorld.invoke(null, player));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasCreatedCharacter(ServerPlayer player) {
        if (player == null || !available()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(wuyuHasCreated.invoke(null, player));
        } catch (Throwable t) {
            return false;
        }
    }

    public static LifeBio readBio(ServerPlayer player) {
        LifeBio bio = new LifeBio();
        if (player == null || !available()) {
            return bio;
        }
        try {
            Object prof = wuyuProfile.invoke(null, player);
            if (prof != null) {
                bio.charTitle = safeStr((String) profileTitle.invoke(prof));
                Object g = profileGender.invoke(prof);
                if (g != null && g != genderNone) {
                    bio.gender = safeStr((String) genderChineseName.invoke(g));
                }
                Set<?> domains = (Set<?>) profileBirthDomains.invoke(prof);
                if (domains != null && !domains.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (Object d : domains) {
                        String cn = safeStr((String) domainChineseName.invoke(d));
                        if (!cn.isEmpty()) {
                            if (!sb.isEmpty()) sb.append("/");
                            sb.append(cn);
                        }
                    }
                    bio.birthDomain = sb.toString();
                }
                Object orig = profileOrigin.invoke(prof);
                if (orig != null) {
                    bio.origin = originChinese((String) originName.invoke(orig));
                }
            }

            int[] standing = (int[]) standingRead.invoke(null, player);
            if (standing != null && standing.length >= 2) {
                bio.fame = standing[0];
                bio.morality = standing[1];
            }

            readHighestFaction(player, bio);
            readRelationCounts(player, bio);
        } catch (Throwable t) {
            BaishishuMod.LOG.debug("百世书：读取五域生平失败 —— {}", t.toString());
        }
        return bio;
    }

    /** 读取玩家当前在五域的势力归属与最高职阶（未入任何势力或未安装 11.22 时返回 EMPTY）。 */
    @SuppressWarnings("unchecked")
    public static FactionStatus readFactionStatus(ServerPlayer player) {
        if (player == null || !available()) {
            return FactionStatus.EMPTY;
        }
        try {
            Object territory = factionTerritoryOf.invoke(null, player.serverLevel());
            if (territory == null) {
                return FactionStatus.EMPTY;
            }
            UUID uuid = player.getUUID();
            Map<String, Integer> memberships = (Map<String, Integer>) factionPlayerMemberships.invoke(territory, uuid);
            if (memberships == null || memberships.isEmpty()) {
                return FactionStatus.EMPTY;
            }
            boolean inAny = false;
            int highestTier = 0;
            boolean elder = false;
            boolean leader = false;
            for (String fId : memberships.keySet()) {
                Object def = resolveFactionDef(territory, fId);
                if (def == null) continue;
                Object rank = factionPlayerRank.invoke(territory, uuid, def);
                if (rank == null) continue;
                inAny = true;
                int tier = (Integer) factionRankTier.invoke(rank);
                if (tier > highestTier) {
                    highestTier = tier;
                }
                if (Boolean.TRUE.equals(factionRankIsElder.invoke(rank))) {
                    elder = true;
                }
                if (Boolean.TRUE.equals(factionRankIsLeader.invoke(rank))
                        || Boolean.TRUE.equals(factionIsRuler.invoke(null, territory, def, uuid, rank))) {
                    leader = true;
                }
            }
            return inAny ? new FactionStatus(true, highestTier, elder, leader) : FactionStatus.EMPTY;
        } catch (Throwable t) {
            return FactionStatus.EMPTY;
        }
    }

    /** 读取玩家此刻所在的五域大域枚举名（如 CENTER/NORTH）；不在五域主世界或处于界壁之外返回空串。 */
    public static String currentDomainName(ServerPlayer player) {
        if (player == null || !available()
                || player.level().dimension() != Level.OVERWORLD
                || !canReshape(player)) {
            return "";
        }
        try {
            BlockPos pos = player.blockPosition();
            Object domain = wuyuDomainAtBent.invoke(null, pos.getX(), pos.getZ());
            return domain == null ? "" : safeStr((String) domainEnumName.invoke(domain));
        } catch (Throwable t) {
            return "";
        }
    }

    /** 在五域既有声望基础上追加名声（保留原有道德值）。 */
    public static boolean addFame(ServerPlayer player, int delta) {
        if (player == null || delta == 0 || !available()) {
            return false;
        }
        try {
            int[] standing = (int[]) standingRead.invoke(null, player);
            int curFame = standing != null && standing.length >= 1 ? standing[0] : 0;
            int curMorality = standing != null && standing.length >= 2 ? standing[1] : 0;
            return Boolean.TRUE.equals(standingWrite.invoke(null, player, curFame + delta, curMorality));
        } catch (Throwable t) {
            return false;
        }
    }

    /** 经 11.22 {@code YuanShiWallet.credit} 幂等发放启动元石（优先充入储值蛊，次之进背包，再不足进待领账本）。 */
    public static CreditOutcome creditYuanShi(ServerPlayer player, int amount, String txKey) {
        if (player == null || amount <= 0 || txKey == null || txKey.isEmpty() || !available()) {
            return CreditOutcome.FAILED;
        }
        try {
            Object res = yuanshiCredit.invoke(null, player, amount, txKey);
            if (res == null) {
                return CreditOutcome.FAILED;
            }
            int credited = (Integer) creditResultCredited.invoke(res);
            int pending = (Integer) creditResultPending.invoke(res);
            boolean duplicate = Boolean.TRUE.equals(creditResultDuplicate.invoke(res));
            String msg = safeStr((String) creditResultMessage.invoke(res));
            return new CreditOutcome(true, credited, pending, duplicate, msg);
        } catch (Throwable t) {
            BaishishuMod.LOG.debug("百世书：发放前世余财失败 —— {}", t.toString());
            return CreditOutcome.FAILED;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<KarmaMemory.NpcKarma> readNotableNpcs(ServerPlayer player, long life, String charTitle) {
        List<KarmaMemory.NpcKarma> out = new ArrayList<>();
        if (player == null || !available()) {
            return out;
        }
        try {
            Object net = relationsActiveNetwork.invoke(null, player);
            if (net == null) {
                return out;
            }
            Map<UUID, Object> entries = (Map<UUID, Object>) relationNetworkEntries.invoke(net);
            if (entries == null || entries.isEmpty()) {
                return out;
            }
            for (Object rel : entries.values()) {
                UUID npcId = (UUID) npcRelNpcId.invoke(rel);
                if (npcId == null) continue;
                String name = safeStr((String) npcRelDisplayName.invoke(rel));
                boolean isCompanion = Boolean.TRUE.equals(npcRelDaoCompanion.invoke(rel));
                boolean isSworn = Boolean.TRUE.equals(npcRelSworn.invoke(rel));
                Object tierObj = npcRelTier.invoke(rel);
                String tier = tierObj == null ? "" : (String) favorTierName.invoke(tierObj);
                String kind = "";
                if (isCompanion) {
                    kind = KarmaMemory.BOND_COMPANION;
                } else if (isSworn) {
                    kind = KarmaMemory.BOND_SWORN;
                } else if ("XUECHOU".equals(tier)) {
                    kind = KarmaMemory.BOND_ENEMY;
                } else if ("ZHIJIAO".equals(tier) || "JIAOXIN".equals(tier)) {
                    kind = KarmaMemory.BOND_FRIEND;
                }
                if (!kind.isEmpty()) {
                    out.add(new KarmaMemory.NpcKarma(life, charTitle, npcId.toString(), name, kind));
                }
            }
            out.sort(Comparator.comparingInt((KarmaMemory.NpcKarma k) -> KarmaMemory.bondPriority(k.bondKind())).reversed());
            if (out.size() > 12) {
                return new ArrayList<>(out.subList(0, 12));
            }
        } catch (Throwable t) {
            BaishishuMod.LOG.debug("百世书：读取五域关系网失败 —— {}", t.toString());
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public static ReshapeResult executeReshape(ServerPlayer player) {
        if (player == null || !canReshape(player)) {
            return new ReshapeResult(false, "当前世界未启用五域角色系统，无法进行投胎重塑。");
        }
        try {
            ServerLevel level = player.serverLevel();
            UUID uuid = player.getUUID();

            // 1. 脱离旧宗门/家族（若为掌门/族长先尝试交接）
            Object territory = factionTerritoryOf.invoke(null, level);
            if (territory != null) {
                Map<String, Integer> memberships = (Map<String, Integer>) factionPlayerMemberships.invoke(territory, uuid);
                if (memberships != null && !memberships.isEmpty()) {
                    for (String fId : new ArrayList<>(memberships.keySet())) {
                        Object def = resolveFactionDef(territory, fId);
                        if (def == null) continue;
                        Object rank = factionPlayerRank.invoke(territory, uuid, def);
                        if (rank != null && Boolean.TRUE.equals(factionIsRuler.invoke(null, territory, def, uuid, rank))) {
                            factionOnLeaderDeath.invoke(null, level, territory, def, player);
                        }
                        factionSetPlayerRank.invoke(territory, uuid, def, null);
                        factionSetPlayerPost.invoke(territory, uuid, def, null, null);
                    }
                    factionIdentityPushNow.invoke(null, player);
                }
            }

            // 2. 清理旧身份的宗门通缉与追杀队
            Object ledger = crimeLedgerOf.invoke(null, level);
            if (ledger != null) {
                Map<String, Object> pursuits = (Map<String, Object>) crimePursuitView.invoke(ledger);
                if (pursuits != null && !pursuits.isEmpty()) {
                    for (Map.Entry<String, Object> e : new ArrayList<>(pursuits.entrySet())) {
                        UUID targetPlayer = (UUID) crimePlayerOfKey.invoke(null, e.getKey());
                        if (uuid.equals(targetPlayer)) {
                            crimeDiscardTeam.invoke(null, level, e.getValue());
                            String fKey = (String) crimeFactionOfKey.invoke(null, e.getKey());
                            crimeClearWanted.invoke(ledger, uuid, fKey);
                        }
                    }
                }
                Map<String, Object> wanted = (Map<String, Object>) crimeWantedView.invoke(ledger);
                if (wanted != null && !wanted.isEmpty()) {
                    for (String key : new ArrayList<>(wanted.keySet())) {
                        UUID targetPlayer = (UUID) crimePlayerOfKey.invoke(null, key);
                        if (uuid.equals(targetPlayer)) {
                            String fKey = (String) crimeFactionOfKey.invoke(null, key);
                            crimeClearWanted.invoke(ledger, uuid, fKey);
                        }
                    }
                }
            }

            // 3. 身份簿满 8 槽时淘汰最早非活跃身份，随后创建全新身份并切换以隔离关系网
            Object book = identityBookOf.invoke(null, player);
            int size = (Integer) identityBookSize.invoke(book);
            UUID activeUuid = (UUID) identityActiveId.invoke(player);
            if (size >= identityBookMax) {
                List<?> identities = (List<?>) identityBookIdentities.invoke(book);
                UUID victimId = null;
                for (Object idObj : identities) {
                    UUID candidateId = (UUID) playerIdentityId.invoke(idObj);
                    if (candidateId != null && !candidateId.equals(activeUuid)) {
                        victimId = candidateId;
                        break;
                    }
                }
                if (victimId == null && !identities.isEmpty()) {
                    victimId = (UUID) playerIdentityId.invoke(identities.get(0));
                }
                if (victimId != null) {
                    relationsForgetIdentity.invoke(null, player, victimId);
                    identityDelete.invoke(null, player, victimId);
                    book = identityBookOf.invoke(null, player);
                }
            }

            String placeholder = pickAvailableTitle(book);
            Object created = identityCreate.invoke(null, player, placeholder, genderNone, originNone);
            if (created != null) {
                UUID newId = (UUID) playerIdentityId.invoke(created);
                identitySwitchTo.invoke(null, player, newId);
            }

            // 4. 清空 CharacterProfile 与名声道德，呼出 11.22 原生五域建角界面
            wuyuApply.invoke(null, player, profileEmpty);
            standingWrite.invoke(null, player, 0, 0);
            characterOpenCreation.invoke(null, player);
            return new ReshapeResult(true, "已脱旧籍、断前尘，请于五域沙盘重择名号与出身。");
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：投胎重塑执行失败 —— {}", t.toString());
            return new ReshapeResult(false, "投胎重塑执行异常，请查看服务端日志。");
        }
    }

    public static void syncCreatedIdentityMetadata(ServerPlayer player) {
        if (player == null || !available()) {
            return;
        }
        try {
            Object prof = wuyuProfile.invoke(null, player);
            Object book = identityBookOf.invoke(null, player);
            if (prof == null || book == null) {
                return;
            }
            Object active = identityBookActive.invoke(book);
            if (active == null) {
                return;
            }
            Object gender = profileGender.invoke(prof);
            Object origin = profileOrigin.invoke(prof);
            Object updated = playerIdentityWithGender.invoke(active, gender);
            updated = playerIdentityWithOrigin.invoke(updated, origin);
            identityReplace.invoke(null, player, updated);
        } catch (Throwable t) {
            BaishishuMod.LOG.debug("百世书：对齐新身份元数据失败 —— {}", t.toString());
        }
    }

    public static KarmaMemory.FactionKarma matchFactionTerritory(
            ServerPlayer player, List<KarmaMemory.FactionKarma> factions, String excludeFactionId) {
        if (player == null || factions == null || factions.isEmpty() || !available()) {
            return null;
        }
        try {
            Object territory = factionTerritoryOf.invoke(null, player.serverLevel());
            if (territory == null) {
                return null;
            }
            double px = player.getX();
            double pz = player.getZ();
            for (KarmaMemory.FactionKarma k : factions) {
                if (k.factionId().isEmpty() || k.factionId().equals(excludeFactionId)) {
                    continue;
                }
                Object def = resolveFactionDef(territory, k.factionId());
                if (def == null) continue;
                int[] origin = (int[]) factionPlacementOrigin.invoke(territory, def);
                double tx;
                double tz;
                if (origin != null && origin.length >= 2) {
                    tx = origin[0];
                    tz = origin[1];
                } else {
                    int[] chunk = (int[]) factionAnchorChunk.invoke(territory, def);
                    if (chunk == null || chunk.length < 2) continue;
                    tx = chunk[0] * 16.0 + 8.0;
                    tz = chunk[1] * 16.0 + 8.0;
                }
                double dx = px - tx;
                double dz = pz - tz;
                if (dx * dx + dz * dz <= 96.0 * 96.0) {
                    return k;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void readHighestFaction(ServerPlayer player, LifeBio bio) throws Exception {
        Object territory = factionTerritoryOf.invoke(null, player.serverLevel());
        if (territory == null) return;
        UUID uuid = player.getUUID();
        Map<String, Integer> memberships = (Map<String, Integer>) factionPlayerMemberships.invoke(territory, uuid);
        if (memberships == null || memberships.isEmpty()) return;

        int bestTier = -1;
        Object bestDef = null;
        Object bestRank = null;
        for (String fId : memberships.keySet()) {
            Object def = resolveFactionDef(territory, fId);
            if (def == null) continue;
            Object rank = factionPlayerRank.invoke(territory, uuid, def);
            if (rank == null) continue;
            int tier = (Integer) factionRankTier.invoke(rank);
            if (tier > bestTier) {
                bestTier = tier;
                bestDef = def;
                bestRank = rank;
            }
        }
        if (bestDef != null && bestRank != null) {
            bio.factionId = safeStr((String) factionDefKey.invoke(bestDef));
            String full = safeStr((String) factionDefFullName.invoke(bestDef));
            bio.factionName = full.isEmpty() ? safeStr((String) factionDefChineseName.invoke(bestDef)) : full;
            Object kind = factionDefKind.invoke(bestDef);
            bio.factionRank = safeStr((String) factionRankDisplayName.invoke(bestRank, kind));
        }
    }

    @SuppressWarnings("unchecked")
    private static void readRelationCounts(ServerPlayer player, LifeBio bio) throws Exception {
        Object net = relationsActiveNetwork.invoke(null, player);
        if (net == null) return;
        Map<UUID, Object> entries = (Map<UUID, Object>) relationNetworkEntries.invoke(net);
        if (entries == null || entries.isEmpty()) return;
        for (Object rel : entries.values()) {
            boolean isCompanion = Boolean.TRUE.equals(npcRelDaoCompanion.invoke(rel));
            boolean isSworn = Boolean.TRUE.equals(npcRelSworn.invoke(rel));
            Object tierObj = npcRelTier.invoke(rel);
            String tier = tierObj == null ? "" : (String) favorTierName.invoke(tierObj);
            if (isCompanion) bio.companionCount++;
            if (isSworn) bio.swornCount++;
            if ("ZHIJIAO".equals(tier) || "JIAOXIN".equals(tier)) bio.friendCount++;
            if ("XUECHOU".equals(tier)) bio.enemyCount++;
        }
    }

    @SuppressWarnings("unchecked")
    private static Object resolveFactionDef(Object territory, String key) throws Exception {
        if (key == null || key.isEmpty()) return null;
        Object def = factionRegistryByKey.invoke(null, key);
        if (def != null) return def;
        def = factionDynamicByKey.invoke(null, key);
        if (def != null) return def;
        Map<String, Object> playerMap = (Map<String, Object>) factionPlayerFactions.invoke(territory);
        return playerMap == null ? null : playerMap.get(key);
    }

    private static String pickAvailableTitle(Object book) throws Exception {
        for (String cand : RESHAPE_PLACEHOLDER_TITLES) {
            if (!Boolean.TRUE.equals(identityBookTitleTaken.invoke(book, cand, null))) {
                return cand;
            }
        }
        return "尘" + (System.currentTimeMillis() % 1000);
    }

    private static String originChinese(String enumName) {
        if (enumName == null) return "";
        return switch (enumName) {
            case "WANDERER" -> "散修";
            case "FAMILY_SECT" -> "家族/宗门";
            default -> "";
        };
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }
}
