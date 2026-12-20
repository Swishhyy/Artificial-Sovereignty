package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.io.IOException;
import java.util.List;

/**
 * What follows a coronation under succession.json: the successor's model from the administrator's list,
 * and optional instability, where rival claimants are recorded and, under civil_war, the first loaded one
 * secedes with the citizens it commands into a vacant reserved slot, at war with the crown.
 */
public final class Accession {
    /** Claim radius of a civil-war realm around its claimant; it overlaps (disputes) the old claim. */
    static final int CIVIL_WAR_RADIUS = 16;
    private static final int MAX_RELATIONSHIPS = 128;

    private Accession() {}

    public static void afterCoronation(MinecraftServer server, Realm realm, String kingId, KingdomState state, SuccessionSettings settings) {
        switchModel(server, realm, kingId, state, settings);
        if (!settings.claimants()) return;
        List<String> claimants = Claimants.of(state);
        state.succession().claimants = claimants.isEmpty() ? null : claimants;
        if (claimants.isEmpty()) return;
        realm.event(server, kingId, "succession", "Rival claims to your crown: " + claimants);
        if (settings.civilWar()) civilWar(server, realm, kingId, state, settings, claimants);
    }

    private static void switchModel(MinecraftServer server, Realm realm, String kingId, KingdomState state, SuccessionSettings settings) {
        String model = settings.successorModel(state.generation);
        boolean same = realm.config().kings().stream().anyMatch(king -> king.id().equals(kingId) && king.model().equals(model));
        if (model == null || same) return;
        try {
            realm.setModel(kingId, model);
        } catch (IOException | IllegalArgumentException failure) {
            ArtificialSovereignty.LOGGER.error("Could not switch King {} to successor model {}", kingId, model, failure);
        }
    }

    private static void civilWar(MinecraftServer server, Realm realm, String kingId, KingdomState crown, SuccessionSettings settings, List<String> claimants) {
        var slots = ReservedSlots.vacant(settings, realm.config(), realm.kingdoms());
        if (slots.isEmpty()) return;
        for (String claimant : claimants) {
            Citizen rebel = realm.loaded(server, claimant);
            if (rebel == null || !rebel.isAlive()) continue;
            String slot = slots.getFirst();
            KingdomState rebels = Secession.split(server, realm, kingId, crown, slot, rebel, Claimants.followers(crown, claimant),
                CIVIL_WAR_RADIUS, false, "civil war");
            if (rebels == null) return;
            if (realm.config().rules().allowKingWarfare()) {
                long day = server.overworld().getGameTime() / 24000L;
                hostile(crown, slot, day);
                hostile(rebels, kingId, day);
            }
            realm.event(server, kingId, "war", "Civil war: claimant " + claimant + " broke away as " + slot);
            realm.event(server, slot, "war", "Civil war: you broke away from " + kingId + " to press your claim");
            return;
        }
    }

    private static void hostile(KingdomState kingdom, String enemy, long day) {
        var relationships = kingdom.government.relationships;
        if (relationships.size() < MAX_RELATIONSHIPS || relationships.containsKey("king:" + enemy))
            kingdom.government.setRelationship("king:" + enemy, FriendlyFire.HOSTILE);
        kingdom.military().wars.putIfAbsent(enemy, day);
    }
}
