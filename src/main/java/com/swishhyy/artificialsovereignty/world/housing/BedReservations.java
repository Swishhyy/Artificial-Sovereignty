package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashSet;
import java.util.Set;

/**
 * Beds owned by Kings and citizens of every kingdom, keyed by dimension and packed foot position.
 * A bed saved without a dimension (older saves) is treated as owned in every dimension.
 */
public final class BedReservations {
    private static final String ANY_DIMENSION = "";
    private final Set<String> owned = new HashSet<>();

    public static BedReservations none() {
        return new BedReservations();
    }

    public static BedReservations of(Iterable<KingdomState> kingdoms) {
        BedReservations reservations = new BedReservations();
        for (KingdomState kingdom : kingdoms) {
            if (kingdom.kingBehavior != null) reservations.reserve(kingdom.kingBehavior);
            for (CitizenState worker : kingdom.workers) reservations.reserve(worker);
        }
        return reservations;
    }

    public boolean reserved(String dimension, long foot) {
        return owned.contains(key(dimension, foot)) || owned.contains(key(ANY_DIMENSION, foot));
    }

    /** Records the citizen's current bed, if it has one. */
    public void reserve(CitizenState citizen) {
        if (citizen.bed != null) owned.add(ownedKey(citizen));
    }

    /** Gives the citizen the bed and reserves it so the same pass cannot hand it out twice. */
    public void assign(CitizenState citizen, String dimension, long foot) {
        citizen.bed = Long.toString(foot);
        citizen.bedDimension = dimension;
        owned.add(key(dimension, foot));
    }

    /** Frees the citizen's bed; the citizen is homeless until it is given another. */
    public void release(CitizenState citizen) {
        if (citizen.bed != null) owned.remove(ownedKey(citizen));
        citizen.bed = null;
        citizen.bedDimension = null;
    }

    private static String ownedKey(CitizenState citizen) {
        return (citizen.bedDimension == null ? ANY_DIMENSION : citizen.bedDimension) + "|" + citizen.bed.trim();
    }

    private static String key(String dimension, long foot) {
        return dimension + "|" + foot;
    }
}
