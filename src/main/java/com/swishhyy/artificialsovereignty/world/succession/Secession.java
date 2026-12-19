package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.military.Area;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.military.Captivity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;
import java.io.IOException;
import java.util.Collection;

/**
 * Seats a kingdom split off from another (granted independence or a civil-war claimant) under a vacant
 * reserved King slot. The slot is enabled first, so a failed config write moves nobody. The ruler is an
 * existing loaded citizen; no entity is spawned and nobody is in two kingdoms.
 */
public final class Secession {
    static final String KING_TAG = "artificial_sovereignty_king";
    static final String WORKER_TAG = "artificial_sovereignty_worker";

    private Secession() {}

    /**
     * Moves {@code ruler} and {@code followers} out of {@code parent} into slot {@code slot}, claiming a square of half-width
     * {@code radius} around the ruler. With {@code carve} the square is ceded by the parent; otherwise the claims
     * overlap and are disputed. Returns the new kingdom, or null when the slot could not be enabled.
     */
    public static KingdomState split(MinecraftServer server, Realm realm, String parentId, KingdomState parent, String slot,
                                     Villager ruler, Collection<String> followers, int radius, boolean carve, String how) {
        String rulerId = ruler.getUUID().toString();
        if (parent.collapsed || parent.kingUuid == null || parent.workers.stream().noneMatch(worker -> worker.uuid.equals(rulerId))
            || !ReservedSlots.vacant(realm.succession(), realm.config(), realm.kingdoms(), slot)) {
            realm.event(server, parentId, "succession", "A " + how + " did not happen: the realm, its would-be ruler or King slot " + slot + " changed");
            return null;
        }
        try {
            realm.enable(slot);
        } catch (IOException | IllegalArgumentException failure) {
            ArtificialSovereignty.LOGGER.error("Could not enable reserved King slot {} for {}", slot, how, failure);
            realm.event(server, parentId, "succession", "A " + how + " failed: the server could not open King slot " + slot);
            return null;
        }
        java.util.Set<String> leaving = new java.util.LinkedHashSet<>(followers);
        leaving.add(rulerId);
        Captivity.freeHeldBy(parent.military, leaving);
        KingdomState child = Realignment.secede(parent, rulerId, followers, how);
        String dimension = ruler.level().dimension().identifier().toString();
        child.kingDimension = dimension;
        child.centerX = ruler.blockPosition().getX();
        child.centerZ = ruler.blockPosition().getZ();
        child.claimEstablished = true;
        child.government.radius = Math.min(radius, realm.config().world().maxClaimRadius());
        child.lastUpkeepDay = server.overworld().getGameTime() / 24000L;
        child.nextReviewTick = server.getTickCount() + 20;
        child.succession().origin = how + " from " + parentId + " on day " + child.lastUpkeepDay;
        if (carve) {
            Military military = parent.military();
            military.ceded.add(new Area(child.centerX, child.centerZ, child.government.radius, dimension, slot));
            while (military.ceded.size() > Military.MAX_AREAS) military.ceded.removeFirst();
        }
        retag(ruler, parentId, slot, true);
        for (var citizen : child.workers) {
            Villager loaded = realm.loaded(server, citizen.uuid);
            if (loaded != null) retag(loaded, parentId, slot, false);
        }
        realm.seat(slot, child);
        realm.event(server, parentId, "succession", how + ": " + ruler.getUUID() + " now rules " + slot + " with "
            + child.workers.size() + " citizen(s) at " + child.centerX + "," + child.centerZ);
        realm.event(server, slot, "succession", "Your realm began by " + how + " from " + parentId + "; you are its first sovereign. Devise your own ideals.");
        return child;
    }

    /** Moves the kingdom tags of a loaded villager; names follow from the kingdom state on their own. */
    public static void retag(Villager villager, String from, String to, boolean king) {
        villager.removeTag("as_" + from);
        villager.addTag("as_" + to);
        villager.removeTag(king ? WORKER_TAG : KING_TAG);
        villager.addTag(king ? KING_TAG : WORKER_TAG);
    }
}
