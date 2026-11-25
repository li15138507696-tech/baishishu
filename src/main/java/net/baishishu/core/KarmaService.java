package net.baishishu.core;

import net.baishishu.compat.LibraryLink;
import net.baishishu.data.KarmaMemory;
import net.baishishu.data.LifeBio;
import net.baishishu.data.PlayerScroll;
import net.baishishu.data.ScrollStore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 11.22 五域生平采集、投胎重塑与前世因果回响服务。
 */
public final class KarmaService {
    private KarmaService() {
    }

    public static boolean refreshBio(ServerPlayer player, PlayerScroll s) {
        if (player == null || s == null || !LibraryLink.available()) {
            return false;
        }
        LifeBio latest = LibraryLink.readBio(player);
        if (!latest.equals(s.currentBio)) {
            s.currentBio.copyFrom(latest);
            return true;
        }
        return false;
    }

    /** 归档当前因果（若上一世已记录则先于重置前补录）并执行 11.22 投胎重塑。 */
    public static String archiveAndReshape(ServerPlayer player, PlayerScroll s) {
        if (player == null || s == null) {
            return "档案不可用。";
        }
        LifeBio latest = LibraryLink.readBio(player);
        long karmaLife = Math.max(1L, s.life - 1);
        String oldTitle = !latest.charTitle.isEmpty() ? latest.charTitle : s.currentBio.charTitle;

        if (!latest.factionId.isEmpty()) {
            KarmaMemory.addFaction(s.karmaFactions, new KarmaMemory.FactionKarma(
                    karmaLife, oldTitle, latest.factionId, latest.factionName, latest.factionRank));
        }
        List<KarmaMemory.NpcKarma> npcs = LibraryLink.readNotableNpcs(player, karmaLife, oldTitle);
        for (KarmaMemory.NpcKarma npc : npcs) {
            KarmaMemory.addNpc(s.karmaNpcs, npc);
        }

        LibraryLink.ReshapeResult res = LibraryLink.executeReshape(player);
        if (!res.ok()) {
            return res.summary();
        }
        s.reshapedThisLife = true;
        s.pendingReshapeSync = true;
        s.currentBio.clear();
        s.visitedDomains.clear();
        s.baselineFactionTier = 0;
        s.baselineLeaderOrFounder = false;
        s.baselineBonds = 0;
        s.baselineStanding = 0;
        ScrollStore.get(player.server).setDirty();
        return null;
    }

    public static void tick(ServerPlayer player, boolean slow) {
        if (player == null || !LibraryLink.available()) {
            return;
        }
        PlayerScroll s = ScrollService.peek(player);
        if (s == null) {
            return;
        }
        boolean dirty = false;

        if (s.pendingReshapeSync && LibraryLink.hasCreatedCharacter(player)) {
            LibraryLink.syncCreatedIdentityMetadata(player);
            ScrollService.applyEffects(player);
            s.pendingReshapeSync = false;
            ScrollService.grantDeferredLibraryLegacies(player, s);
            refreshBio(player, s);
            dirty = true;
            ScrollStore.get(player.server).setDirty();
            ScrollService.sendSnapshot(player);
            return;
        }

        if (refreshBio(player, s)) {
            dirty = true;
            if (ScrollService.updateChallenge(player, s)) {
                dirty = true;
            }
        }

        if (s.configLocked && !s.pendingReshapeSync && Legacies.GUYIN.equals(s.signature) && !s.guyinBroken) {
            LibraryLink.FactionStatus fs = LibraryLink.readFactionStatus(player);
            if (fs.inAnyFaction()) {
                s.guyinBroken = true;
                s.linkProgress.put(LinkProgressRules.K_GUYIN_ACTIVE, 0);
                dirty = true;
                ScrollService.reply(player, "你已入世加入宗门/家族，「孤影散修」本世加成已失效。");
                ScrollStore.get(player.server).setDirty();
                ScrollService.sendSnapshot(player);
            }
        }

        if (slow && s.configLocked && !s.pendingReshapeSync) {
            String dom = LibraryLink.currentDomainName(player);
            if (!dom.isEmpty() && s.visitedDomains.add(dom)) {
                ScrollService.updateChallenge(player, s);
                dirty = true;
            }
        }

        if (slow) {
            if (!s.karmaFactions.isEmpty()) {
                KarmaMemory.FactionKarma hitFaction = LibraryLink.matchFactionTerritory(
                        player, s.karmaFactions, s.currentBio.factionId);
                if (hitFaction != null) {
                    String key = "faction:" + hitFaction.factionId();
                    if (s.echoedThisLife.add(key)) {
                        ScrollService.reply(player, KarmaMemory.factionEchoText(hitFaction));
                        dirty = true;
                    }
                }
            }

            if (s.reshapedThisLife && !s.karmaNpcs.isEmpty()) {
                AABB box = player.getBoundingBox().inflate(12.0);
                List<LivingEntity> nearby = player.level().getEntitiesOfClass(
                        LivingEntity.class, box, e -> e != player && e.isAlive());
                for (LivingEntity entity : nearby) {
                    String uuidStr = entity.getUUID().toString();
                    for (KarmaMemory.NpcKarma nk : s.karmaNpcs) {
                        if (nk.npcUuid().equals(uuidStr)) {
                            String key = "npc:" + uuidStr;
                            if (s.echoedThisLife.add(key)) {
                                ScrollService.reply(player, KarmaMemory.npcEchoText(nk));
                                dirty = true;
                            }
                            break;
                        }
                    }
                }
            }
        }

        if (dirty) {
            ScrollStore.get(player.server).setDirty();
        }
    }
}
