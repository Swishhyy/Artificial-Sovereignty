package com.swishhyy.artificialsovereignty.farming;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Optional food and hunting rules in config/artificial-sovereignty/farming.json. The defaults keep the
 * bread economy unchanged: upkeep is paid in bread only and animals are never hunted.
 *
 * @param upkeepFoods  item ID to bread units one item is worth (1-8) for upkeep and the eat primitive;
 *                     empty means bread only. Bread itself is always accepted at one unit.
 * @param allowHunting lets the hunt primitive kill untamed, unnamed adult animals on the kingdom's own land
 */
public record FarmingSettings(Map<String, Integer> upkeepFoods, Boolean allowHunting) implements SettingsFile.Validated {
    public static final String FILE_NAME = "farming.json";
    static final int MAX_FOODS = 32;
    static final int MAX_VALUE = 8;
    private static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    private static volatile FarmingSettings active = defaults();

    public FarmingSettings {
        Map<String, Integer> normalised = new TreeMap<>();
        if (upkeepFoods != null) upkeepFoods.forEach((item, value) -> normalised.put(item.contains(":") ? item : "minecraft:" + item, value));
        upkeepFoods = java.util.Collections.unmodifiableMap(normalised);
        if (allowHunting == null) allowHunting = false;
    }

    public static FarmingSettings defaults() {
        return new FarmingSettings(Map.of(), false);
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
        return UpkeepPlan.BREAD.equals(item) ? 1 : upkeepFoods.getOrDefault(item, 0);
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
