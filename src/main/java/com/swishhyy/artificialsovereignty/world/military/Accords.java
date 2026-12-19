package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.military.Accord;
import com.swishhyy.artificialsovereignty.military.Area;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.MilitaryOrders.AccordOrders;
import com.swishhyy.artificialsovereignty.military.Territory;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.succession.Realignment;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import com.swishhyy.artificialsovereignty.world.succession.Secession;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.ArrayList;
import java.util.List;

/**
 * Binding accords between two Kings: proposed by one, accepted or rejected by the other, withdrawn by the
 * proposer. Acceptance applies the effects at once: peace ends both declarations and frees prisoners taken
 * from each other, a cession moves a square of claim (warfare.json allowTerritoryTransfer), a merger folds
 * one kingdom into the other (succession.json allowMergers). Everything is checked before anything changes.
 */
final class Accords {
    /** Live proposals a kingdom may have outstanding at once. */
    static final int MAX_OPEN = 4;

    private Accords() {}

    static Runnable prepare(DecisionContext context, AccordOrders orders) {
        KingdomState kingdom = context.kingdom();
        Military current = kingdom.military;
        List<Runnable> steps = new ArrayList<>();
        long open = current == null ? 0 : current.accords.values().stream().filter(accord -> accord.status == Accord.Status.PROPOSED).count();
        if (open + orders.propose().size() > MAX_OPEN)
            throw new IllegalArgumentException("military.accords: at most " + MAX_OPEN + " open proposals; withdraw one first");
        for (Accord proposal : orders.propose()) {
            KingdomState partner = MilitaryHandler.standing(context, proposal.partner, "military.accords.propose");
            if (current != null && current.accords.containsKey(proposal.id) && current.accords.get(proposal.id).status == Accord.Status.PROPOSED)
                throw new IllegalArgumentException("military.accords.propose: accord " + proposal.id + " is still open");
            proposal.proposer = context.kingId();
            checkEffects(context, proposal, kingdom, partner);
            MilitaryHandler.requireEnvoy(context, partner, proposal.partner);
            steps.add(() -> {
                proposal.proposedDay = context.day();
                proposal.changedDay = context.day();
                kingdom.military().keep(proposal);
                MilitaryHandler.announce(context, proposal.partner, "proposes accord " + proposal.key() + " [" + proposal.effects()
                    + "] terms: \"" + proposal.terms + "\"; answer with military.accords.accept or reject");
            });
        }
        for (String key : orders.accept()) {
            Accord accord = addressedToUs(context, key);
            KingdomState proposer = MilitaryHandler.standing(context, accord.proposer, "military.accords.accept");
            checkEffects(context, accord, proposer, kingdom);
            steps.add(() -> settle(context, accord, Accord.Status.ACCEPTED));
        }
        for (String key : orders.reject()) {
            Accord accord = addressedToUs(context, key);
            steps.add(() -> settle(context, accord, Accord.Status.REJECTED));
        }
        for (String id : orders.withdraw()) {
            Accord accord = current == null ? null : current.accords.get(id);
            if (accord == null || accord.status != Accord.Status.PROPOSED)
                throw new IllegalArgumentException("military.accords.withdraw: you have no open accord " + id);
            steps.add(() -> settle(context, accord, Accord.Status.WITHDRAWN));
        }
        return () -> steps.forEach(Runnable::run);
    }

    private static Accord addressedToUs(DecisionContext context, String key) {
        String proposer = key.substring(0, key.indexOf(':'));
        String id = key.substring(key.indexOf(':') + 1);
        KingdomState other = context.kingdoms().get(proposer);
        Accord accord = other == null || other.military == null ? null : other.military.accords.get(id);
        if (accord == null || !context.kingId().equals(accord.partner) || accord.status != Accord.Status.PROPOSED)
            throw new IllegalArgumentException("military.accords: no open accord " + key + " addressed to you");
        return accord;
    }

    /** Throws when the accord's effects could not be applied between these two kingdoms right now. */
    private static void checkEffects(DecisionContext context, Accord accord, KingdomState proposer, KingdomState partner) {
        if (accord.cede != null) {
            if (!WarfareSettings.active().allowTerritoryTransfer()) throw new IllegalArgumentException("military.accords: the server does not allow territory transfer");
            KingdomState ceder = Accord.PROPOSER.equals(accord.cede.by()) ? proposer : partner;
            KingdomState receiver = ceder == proposer ? partner : proposer;
            int radius = Math.min(ceder.government.radius, context.config().world().maxClaimRadius());
            Accord.Cession cede = accord.cede;
            boolean inside = ceder.claimEstablished && radius >= cede.radius()
                && Government.contains(ceder.centerX, ceder.centerZ, cede.x(), cede.z(), radius - cede.radius())
                && Territory.contains(ceder.military, true, ceder.kingDimension, cede.x(), cede.z());
            if (!inside) throw new IllegalArgumentException("military.accords: the ceded square (half-width " + cede.radius() + " at "
                + cede.x() + "," + cede.z() + ") must lie wholly inside " + accord.party(cede.by()) + "'s claim");
            if (Government.contains(cede.x(), cede.z(), ceder.centerX, ceder.centerZ, cede.radius()))
                throw new IllegalArgumentException("military.accords: a cession may not include the ceding claim's center");
            if (ceder.military != null && ceder.military.ceded.size() >= Military.MAX_AREAS
                || receiver.military != null && receiver.military.annexed.size() >= Military.MAX_AREAS)
                throw new IllegalArgumentException("military.accords: at most " + Military.MAX_AREAS + " transferred areas per kingdom");
        }
        if (accord.merge != null) {
            Realm realm = SovereigntyGame.realm();
            if (realm == null || !realm.succession().allowMergers()) throw new IllegalArgumentException("military.accords: the server does not allow mergers");
            KingdomState absorbed = Accord.PROPOSER.equals(accord.merge) ? proposer : partner;
            KingdomState absorber = absorbed == proposer ? partner : proposer;
            if (absorbed.collapsed || absorbed.successionPending || absorbed.kingUuid == null || absorber.kingUuid == null)
                throw new IllegalArgumentException("military.accords: both kingdoms need a reigning King to merge");
            if (realm.loaded(context.server(), absorbed.kingUuid) == null)
                throw new IllegalArgumentException("military.accords: the King who gives up its crown must be loaded to merge");
            int citizens = absorber.workers.size() + absorbed.workers.size() + 1;
            if (citizens > context.config().limits().maxVillagersPerKing() - 1)
                throw new IllegalArgumentException("military.accords: the merged kingdom would exceed the server's citizen limit");
        }
    }

    private static void settle(DecisionContext context, Accord accord, Accord.Status status) {
        accord.status = status;
        accord.changedDay = context.day();
        String self = context.kingId();
        String other = self.equals(accord.proposer) ? accord.partner : accord.proposer;
        if (status == Accord.Status.ACCEPTED) {
            KingdomState proposer = context.kingdoms().get(accord.proposer);
            KingdomState partner = context.kingdoms().get(accord.partner);
            try {
                if (proposer == null || partner == null || proposer.collapsed || partner.collapsed)
                    throw new IllegalArgumentException("a party no longer stands");
                // An earlier order in the same decision may have changed either kingdom since prepare.
                checkEffects(context, accord, proposer, partner);
                apply(context, accord);
            } catch (IllegalArgumentException changed) {
                accord.status = Accord.Status.FAILED;
                accord.failure = changed.getMessage();
            }
        }
        MilitaryHandler.announce(context, other, accord.status.id() + " accord " + accord.key() + " [" + accord.effects() + "]");
    }

    private static void apply(DecisionContext context, Accord accord) {
        KingdomState proposer = context.kingdoms().get(accord.proposer);
        KingdomState partner = context.kingdoms().get(accord.partner);
        if (accord.peace) {
            MilitaryHandler.endHostility(proposer, accord.partner);
            MilitaryHandler.endHostility(partner, accord.proposer);
            Captivity.exchange(proposer.military, accord.proposer, partner.military, accord.partner);
        }
        if (accord.cede != null) {
            boolean proposerCedes = Accord.PROPOSER.equals(accord.cede.by());
            KingdomState ceder = proposerCedes ? proposer : partner;
            KingdomState receiver = proposerCedes ? partner : proposer;
            Accord.Cession cede = accord.cede;
            ceder.military().ceded.add(new Area(cede.x(), cede.z(), cede.radius(), ceder.kingDimension, accord.party(proposerCedes ? Accord.PARTNER : Accord.PROPOSER)));
            receiver.military().annexed.add(new Area(cede.x(), cede.z(), cede.radius(), ceder.kingDimension, accord.party(cede.by())));
        }
        if (accord.merge != null) merge(context, accord);
    }

    private static void merge(DecisionContext context, Accord accord) {
        Realm realm = SovereigntyGame.realm();
        String absorbedId = accord.party(accord.merge);
        String absorberId = accord.party(Accord.PROPOSER.equals(accord.merge) ? Accord.PARTNER : Accord.PROPOSER);
        KingdomState absorbed = context.kingdoms().get(absorbedId);
        KingdomState absorber = context.kingdoms().get(absorberId);
        String formerKing = absorbed.kingUuid;
        List<String> moving = new ArrayList<>(absorbed.workers.stream().map((CitizenState worker) -> worker.uuid).toList());
        moving.add(formerKing);
        Captivity.freeHeldBy(absorbed.military, moving);
        Realignment.merge(absorber, absorberId, absorbed, absorbedId);
        realm.reindex();
        for (String uuid : moving) {
            Villager loaded = realm.loaded(context.server(), uuid);
            if (loaded != null) Secession.retag(loaded, absorbedId, absorberId, false);
        }
        context.events().append(absorberId, "succession", absorbedId + " merged into your realm; its former King " + formerKing + " is now your citizen");
        context.events().append(absorbedId, "succession", "Your realm merged into " + absorberId + "; it ends here");
    }
}
