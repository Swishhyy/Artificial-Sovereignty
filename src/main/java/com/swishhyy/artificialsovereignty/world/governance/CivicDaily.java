package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.CivicRecords;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Politics;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Once-per-day civic upkeep of one kingdom: expiring treaties, laws, sentences and bounties, assessing
 * member tax arrears, and moving citizen loyalty, rebellion and leadership challenges.
 */
final class CivicDaily {
    private final CivicWorld world;
    private final LawEnforcement laws;
    private final Supplier<GovernanceSettings> settings;

    CivicDaily(CivicWorld world, LawEnforcement laws, Supplier<GovernanceSettings> settings) {
        this.world = world;
        this.laws = laws;
        this.settings = settings;
    }

    void run(MinecraftServer server, String id, KingdomState state) {
        long day = CivicWorld.day(server);
        CivicRecords civic = state.civic();
        for (Treaty treaty : civic.treaties.expire(day)) world.event(server, id, "treaty_expired", treaty.toString());
        if (civic.civicDay >= day) return;
        civic.civicDay = day;
        for (String law : state.government.expireLaws(day)) world.event(server, id, "law_expired", "Law " + law + " expired and was repealed");
        for (String name : civic.justice.expire(day, settings.get().fineExpiryDays())) world.event(server, id, "released", name + " completed detention");
        for (String uuid : civic.justice.expireCitizenDetentions(day)) world.event(server, id, "released", "Citizen " + uuid + " completed detention");
        for (String name : civic.bounties.expire(day)) world.event(server, id, "bounty_expired", "The bounty on " + name + " lapsed unclaimed");
        civic.citizenship.retainUndecided(state.members);
        civic.appointments.retain(state.government.offices.keySet());
        for (String holder : civic.appointments.citizenHolders())
            if (state.workers.stream().noneMatch(worker -> holder.equals(worker.uuid))) civic.appointments.removeHolder(holder);
        assessTax(server, id, state, day);
        politics(server, id, state, day);
        world.save();
    }

    private void assessTax(MinecraftServer server, String id, KingdomState state, long day) {
        List<String> behind = state.civic().taxes.assess(day, state.members, state.taxPaidDay, state.government.taxBread > 0);
        if (behind.isEmpty()) return;
        world.event(server, id, "tax_arrears", "Members behind on tax: " + behind);
        for (String name : behind) {
            ServerPlayer player = server.getPlayerList().getPlayerByName(name);
            if (player == null) continue;
            player.sendSystemMessage(Component.literal("[" + id + "] You owe " + state.civic().taxes.arrears(name)
                + " days of member tax. Pay with \"@" + id + " pay tax\" near the King."));
            laws.enforce(server, id, state, player, "tax_arrears", null);
        }
    }

    private void politics(MinecraftServer server, String id, KingdomState state, long day) {
        GovernanceSettings rules = settings.get();
        CivicRecords civic = state.civic();
        List<Politics.Condition> conditions = new ArrayList<>();
        for (CitizenState citizen : state.workers)
            conditions.add(new Politics.Condition(citizen.uuid, citizen.hungerDays, citizen.bed == null,
                civic.justice.citizenDetained(citizen.uuid, day), !civic.appointments.officesOf(citizen.uuid).isEmpty()));
        for (Politics.Change change : civic.politics.advance(day, conditions, rules.rebellionLoyalty(), rules.rebellionSharePercent(), rules.allowRebellion())) {
            world.event(server, id, change.category(), change.summary());
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        }
        if (!rules.allowRebellion() || !rules.allowLeadershipChallenge()) return;
        List<String> citizens = state.workers.stream().map(worker -> worker.uuid).toList();
        for (String challenger : civic.politics.challengers(citizens, rules.challengeAfterDays()))
            if (challenge(server, id, state, challenger)) return;
    }

    /** Crowns a loaded challenger while the King is loaded too, so both name tags and tags change together. */
    private boolean challenge(MinecraftServer server, String id, KingdomState state, String challenger) {
        Villager king = world.king(server, state);
        Villager usurper = world.villager(server, challenger);
        if (king == null || usurper == null || !king.isAlive() || !usurper.isAlive()) return false;
        String deposedUuid = state.kingUuid;
        CitizenState deposed = Usurpation.crown(state, challenger);
        king.removeTag("artificial_sovereignty_king");
        king.addTag("artificial_sovereignty_worker");
        king.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.citizen(id, state.identity, deposed.title, deposedUuid, deposed.givenName));
        usurper.removeTag("artificial_sovereignty_worker");
        usurper.addTag("artificial_sovereignty_king");
        usurper.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.king(id, state.identity, state.generation,
            com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state)));
        state.nextReviewTick = server.getTickCount() + 20;
        world.event(server, id, "leadership_challenge", "Rebel leader " + challenger + " overthrew sovereign " + deposedUuid
            + " and rules as sovereign #" + state.generation + "; the former sovereign lives on as a citizen. Devise your own ideals.");
        return true;
    }
}
