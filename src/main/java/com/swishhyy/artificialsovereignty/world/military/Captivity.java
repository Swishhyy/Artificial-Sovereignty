package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * A prisoner walks beside its captor instead of running its own template. It goes free as soon as its
 * captor is dead, unloaded, in another dimension or too far away, or when the captor's King releases it.
 */
public final class Captivity {
    /** Beyond this distance from its captor a prisoner slips away. */
    static final double ESCAPE_DISTANCE = 16;
    private static final double KEEP_CLOSE_SQR = 9;
    private static final double LED_SPEED = 0.8;

    private Captivity() {}

    /** True while the citizen is held this step; frees it (in both kingdoms' records) when it is no longer held. */
    public static boolean held(MinecraftServer server, CitizenState citizen, Villager villager) {
        if (citizen.captor == null) return false;
        Realm realm = SovereigntyGame.realm();
        Villager captor = realm == null ? null : realm.loaded(server, citizen.captor);
        if (captor != null && captor.isAlive() && captor.level() == villager.level() && captor.distanceTo(villager) <= ESCAPE_DISTANCE) {
            if (villager.distanceToSqr(captor) > KEEP_CLOSE_SQR) villager.getNavigation().moveTo(captor, LED_SPEED);
            else villager.getNavigation().stop();
            return true;
        }
        String captorKingdom = realm == null ? null : realm.kingdomOf(citizen.captor);
        free(citizen);
        if (realm != null && captorKingdom != null) {
            KingdomState holders = realm.kingdoms().get(captorKingdom);
            if (holders != null && holders.military != null) holders.military.prisoners.remove(citizen.uuid);
            realm.event(server, captorKingdom, "war", "Prisoner " + Engagement.shortId(citizen.uuid) + " escaped");
        }
        String own = realm == null ? null : realm.kingdomOf(citizen.uuid);
        if (own != null) realm.event(server, own, "war", "Citizen " + Engagement.shortId(citizen.uuid) + " escaped captivity");
        return false;
    }

    /** Frees one of our prisoners on the King's order; recorded in both kingdoms. */
    static void release(DecisionContext context, String uuid) {
        context.kingdom().military().prisoners.remove(uuid);
        CitizenState prisoner = citizen(uuid);
        if (prisoner == null) return;
        free(prisoner);
        Realm realm = SovereigntyGame.realm();
        String home = realm == null ? null : realm.kingdomOf(uuid);
        context.events().append(context.kingId(), "war", "Released prisoner " + Engagement.shortId(uuid));
        if (home != null) context.events().append(home, "war", context.kingId() + " released our citizen " + Engagement.shortId(uuid));
    }

    /** Frees every prisoner one kingdom holds from another, both ways (used when peace is agreed). */
    static void exchange(Military first, String firstId, Military second, String secondId) {
        releaseFrom(first, secondId);
        releaseFrom(second, firstId);
    }

    private static void releaseFrom(Military holder, String origin) {
        if (holder == null) return;
        holder.prisoners.entrySet().removeIf(entry -> {
            if (!origin.equals(entry.getValue().origin())) return false;
            CitizenState prisoner = citizen(entry.getKey());
            if (prisoner != null) free(prisoner);
            return true;
        });
    }

    /** Frees the prisoners {@code holder} keeps whose captor is one of {@code captors} (citizens leaving the kingdom). */
    public static void freeHeldBy(Military holder, java.util.Collection<String> captors) {
        if (holder == null) return;
        holder.prisoners.entrySet().removeIf(entry -> {
            if (!captors.contains(entry.getValue().captor())) return false;
            CitizenState prisoner = citizen(entry.getKey());
            if (prisoner != null) free(prisoner);
            return true;
        });
    }

    /** Drops records of prisoners who died, escaped or changed kingdom since they were taken. */
    static void prune(Military military) {
        military.prisoners.entrySet().removeIf(entry -> {
            CitizenState prisoner = citizen(entry.getKey());
            return prisoner == null || !entry.getValue().captor().equals(prisoner.captor);
        });
    }

    /** Clears the prisoner mark; the citizen resumes its own template from where it stopped. */
    static void free(CitizenState citizen) {
        citizen.captor = null;
        citizen.currentAction = null;
    }

    /** Whether this entity is a citizen currently held prisoner by anyone; prisoners are never attacked. */
    static boolean isPrisoner(Entity entity) {
        CitizenState citizen = citizen(entity.getUUID().toString());
        return citizen != null && citizen.captor != null;
    }

    /** The CitizenState of a managed citizen (never the King), or null. */
    static CitizenState citizen(String uuid) {
        Realm realm = SovereigntyGame.realm();
        String kingdom = realm == null ? null : realm.kingdomOf(uuid);
        KingdomState state = kingdom == null ? null : realm.kingdoms().get(kingdom);
        if (state == null) return null;
        return state.workers.stream().filter(worker -> uuid.equals(worker.uuid)).findFirst().orElse(null);
    }
}
