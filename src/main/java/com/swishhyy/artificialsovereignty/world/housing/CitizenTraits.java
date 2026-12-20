package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.ArrayList;
import java.util.List;

/**
 * Optional personal traits (housing.json personalTraits and lifespanDays): age, loyalty, a favourite food
 * and a short personal history. Derived deterministically from the citizen's UUID where a trait is innate.
 * Minecraft-free so the rules stay unit-testable.
 */
public final class CitizenTraits {
    public static final int START_LOYALTY = 60;
    /** Below this loyalty a citizen works at half pace. */
    public static final int DISLOYAL_BELOW = 25;
    static final int DAILY_CONTENT_GAIN = 3;
    static final int HUNGRY_DAY_LOSS = 10;
    static final int HOMELESS_DAY_LOSS = 5;
    public static final int FAVOURITE_MEAL_GAIN = 5;
    static final int MAX_HISTORY = 6;
    static final int MAX_HISTORY_CHARACTERS = 80;
    /** Personal lifespans spread from 80% to 120% of the configured lifespan. */
    static final int LIFESPAN_SPREAD_PERCENT = 40;
    static final int LIFESPAN_MIN_PERCENT = 80;
    static final List<String> FAVOURITE_FOODS = List.of("bread", "baked_potato", "cooked_beef", "cooked_porkchop",
        "cooked_chicken", "cooked_mutton", "cooked_cod", "cooked_salmon", "apple", "carrot", "melon_slice",
        "sweet_berries", "pumpkin_pie", "cookie", "mushroom_stew", "beetroot_soup");

    private CitizenTraits() {}

    /** Fills in traits a citizen does not have yet; existing citizens start aging when traits are enabled. */
    public static void initialise(CitizenState citizen, long day, boolean personal) {
        if (citizen.bornDay < 0) citizen.bornDay = day;
        if (!personal) return;
        if (citizen.loyalty == null) citizen.loyalty = START_LOYALTY;
        if (citizen.favouriteFood == null) citizen.favouriteFood = favouriteFood(citizen.uuid);
    }

    /** The innate favourite food (item path) of the citizen with this UUID. */
    public static String favouriteFood(String uuid) {
        return FAVOURITE_FOODS.get(Math.floorMod(String.valueOf(uuid).hashCode(), FAVOURITE_FOODS.size()));
    }

    /** Days this citizen lives under a configured lifespan: 80-120% of it, fixed per UUID. */
    public static long personalLifespan(String uuid, int lifespanDays) {
        int percent = LIFESPAN_MIN_PERCENT + Math.floorMod(String.valueOf(uuid).hashCode() / FAVOURITE_FOODS.size(), LIFESPAN_SPREAD_PERCENT + 1);
        return (long) lifespanDays * percent / 100;
    }

    public static boolean oldAgeReached(CitizenState citizen, long day, int lifespanDays) {
        return lifespanDays > 0 && citizen.bornDay >= 0 && day - citizen.bornDay >= personalLifespan(citizen.uuid, lifespanDays);
    }

    /** One day's loyalty change: content citizens slowly gain, hunger and homelessness cost. Clamped 0-100. */
    public static int dailyLoyalty(int loyalty, boolean hungry, boolean homeless) {
        int change = hungry || homeless ? -(hungry ? HUNGRY_DAY_LOSS : 0) - (homeless ? HOMELESS_DAY_LOSS : 0) : DAILY_CONTENT_GAIN;
        return clamp(loyalty + change);
    }

    public static void addLoyalty(CitizenState citizen, int change) {
        citizen.loyalty = clamp((citizen.loyalty == null ? START_LOYALTY : citizen.loyalty) + change);
    }

    public static boolean disloyal(CitizenState citizen) {
        return citizen.loyalty != null && citizen.loyalty < DISLOYAL_BELOW;
    }

    /** Appends a dated history line, keeping the newest {@link #MAX_HISTORY}. */
    public static void remember(CitizenState citizen, long day, String event) {
        if (citizen.history == null) citizen.history = new ArrayList<>();
        String text = event.length() > MAX_HISTORY_CHARACTERS ? event.substring(0, MAX_HISTORY_CHARACTERS) : event;
        citizen.history.add("day " + day + " " + text);
        while (citizen.history.size() > MAX_HISTORY) citizen.history.removeFirst();
    }

    /** "age 12d loyalty 63 likes apple, last: day 9 went hungry", or "" before traits were assigned. */
    public static String describe(CitizenState citizen, long day) {
        if (citizen.loyalty == null) return "";
        StringBuilder text = new StringBuilder(" age ").append(citizen.bornDay < 0 ? 0 : day - citizen.bornDay).append("d loyalty ")
            .append(citizen.loyalty).append(disloyal(citizen) ? " (disloyal, half pace)" : "").append(" likes ").append(citizen.favouriteFood);
        if (citizen.history != null && !citizen.history.isEmpty()) text.append(", last: ").append(citizen.history.getLast());
        return text.toString();
    }

    private static int clamp(int loyalty) {
        return Math.max(0, Math.min(100, loyalty));
    }
}
