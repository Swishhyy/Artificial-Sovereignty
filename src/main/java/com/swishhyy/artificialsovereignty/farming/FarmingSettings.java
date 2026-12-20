package com.swishhyy.artificialsovereignty.farming;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Optional food and hunting rules in config/artificial-sovereignty/farming.json. Bread is always one unit of
 * upkeep; by default other vanilla foods count too, worth their hunger value (see {@link VanillaFoods}).
 *
 * @param upkeepFoods  item ID to bread units one item is worth (1-8) for upkeep and the eat primitive; these
 *                     override the vanilla table. Bread itself is always accepted at one unit.
 * @param allowHunting lets the hunt primitive kill untamed, unnamed adult animals on the kingdom's own land
 * @param vanillaFoods whether the vanilla food table applies (default true; false means bread and upkeepFoods only)
 */
public record FarmingSettings(Map<String, Integer> upkeepFoods, Boolean allowHunting, Boolean vanillaFoods) implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/farming.json";
    static final int MAX_FOODS = 32;
    static final int MAX_VALUE = 8;
    private static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    private static volatile FarmingSettings active = defaults();

    public FarmingSettings {
        Map<String, Integer> normalised = new TreeMap<>();
        if (upkeepFoods != null) upkeepFoods.forEach((item, value) -> normalised.put(item.contains(":") ? item : "minecraft:" + item, value));
        upkeepFoods = java.util.Collections.unmodifiableMap(normalised);
        if (allowHunting == null) allowHunting = false;
        if (vanillaFoods == null) vanillaFoods = true;
    }

    public FarmingSettings(Map<String, Integer> upkeepFoods, Boolean allowHunting) {
        this(upkeepFoods, allowHunting, null);
    }

    public static FarmingSettings defaults() {
        return new FarmingSettings(Map.of(), false, true);
    }

    /** Every food that pays upkeep besides bread, with its bread units: the vanilla table, then the admin's overrides. */
    public Map<String, Integer> foodValues() {
        if (!vanillaFoods) return upkeepFoods;
        Map<String, Integer> values = new TreeMap<>(VanillaFoods.VALUES);
        values.putAll(upkeepFoods);
        return java.util.Collections.unmodifiableMap(values);
    }

    public static FarmingSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, FarmingSettings.class, FarmingSettings::defaults);
    }

    public static FarmingSettings active() {
        return active;
    }

    public static void activate(FarmingSettings settings) {
        active = settings;
    }

    /** Bread units of one item, 1 for bread, 0 when the item does not pay upkeep. */
    public int breadValue(String item) {
        if (UpkeepPlan.BREAD.equals(item)) return 1;
        Integer explicit = upkeepFoods.get(item);
        if (explicit != null) return explicit;
        return vanillaFoods ? VanillaFoods.VALUES.getOrDefault(item, 0) : 0;
    }

    @Override
    public void validate() {
        if (upkeepFoods.size() > MAX_FOODS) throw new IllegalArgumentException("upkeepFoods allows at most " + MAX_FOODS + " items");
        upkeepFoods.forEach((item, value) -> {
            if (!ITEM.matcher(item).matches()) throw new IllegalArgumentException("upkeepFoods has an invalid item ID " + item);
            if (value == null || value < 1 || value > MAX_VALUE)
                throw new IllegalArgumentException("upkeepFoods value for " + item + " must be 1-" + MAX_VALUE + " bread units");
        });
    }
}
