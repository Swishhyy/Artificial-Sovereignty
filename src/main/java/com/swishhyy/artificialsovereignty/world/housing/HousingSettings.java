package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Optional housing rules and citizen characteristics in config/artificial-sovereignty/housing.json.
 * The base bed rules (light, dedicated, safe) stay in config.json. Every option here defaults to off;
 * zero numeric components take their defaults so older or partial files keep loading.
 *
 * @param roofHeight            0 = off; otherwise a solid block must be within this many blocks above both bed halves
 * @param requireEnclosure      the space above the bed must not see the sky
 * @param minInteriorAir        0 = off; connected air cells needed around the bed
 * @param checkIntervalTicks    how often beds are rechecked and homeless citizens rehoused
 * @param fatigueDays           0 = off; days without the sleep primitive before a citizen works slower
 * @param fatiguedStepPercent   behavior steps a fatigued citizen keeps, as a percentage
 * @param characteristics       enables experience, proficiency and morale
 * @param actionsPerProficiencyPercent successful actions in one template per +1% proficiency
 * @param maxProficiencyPercent proficiency cap, 100-300
 * @param hungerMoralePenalty   morale lost per unpaid upkeep day
 * @param homelessMoralePenalty morale lost while homeless
 * @param requireEntrance       air (or a door or fence gate) above the bed must connect to the open sky within 8 blocks
 * @param hazardRadius          how far from the bed lava, fire, cactus or magma make it unsafe (1-8, default 2)
 * @param personalTraits        enables age, loyalty, a favourite food and a short personal history per citizen
 * @param lifespanDays          0 = off; otherwise citizens die of old age after about this many days (each 80-120% of it)
 */
public record HousingSettings(int roofHeight, boolean requireEnclosure, int minInteriorAir, int checkIntervalTicks,
                              int fatigueDays, int fatiguedStepPercent,
                              boolean characteristics, int actionsPerProficiencyPercent, int maxProficiencyPercent,
                              int hungerMoralePenalty, int homelessMoralePenalty,
                              boolean requireEntrance, int hazardRadius, boolean personalTraits, int lifespanDays) implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/housing.json";
    static final int MAX_ROOF_HEIGHT = 16;
    static final int MAX_INTERIOR_AIR = 512;
    static final int DEFAULT_HAZARD_RADIUS = 2;
    static final int MAX_HAZARD_RADIUS = 8;
    static final int MIN_LIFESPAN_DAYS = 5;
    static final int MAX_LIFESPAN_DAYS = 100_000;

    public HousingSettings {
        if (checkIntervalTicks == 0) checkIntervalTicks = 600;
        if (fatiguedStepPercent == 0) fatiguedStepPercent = 50;
        if (actionsPerProficiencyPercent == 0) actionsPerProficiencyPercent = 10;
        if (maxProficiencyPercent == 0) maxProficiencyPercent = 150;
        if (hungerMoralePenalty == 0) hungerMoralePenalty = 20;
        if (homelessMoralePenalty == 0) homelessMoralePenalty = 30;
        if (hazardRadius == 0) hazardRadius = DEFAULT_HAZARD_RADIUS;
    }

    public static HousingSettings defaults() {
        return new HousingSettings(0, false, 0, 0, 0, 0, false, 0, 0, 0, 0, false, 0, false, 0);
    }

    public static HousingSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, HousingSettings.class, HousingSettings::defaults);
    }

    @Override
    public void validate() {
        require(roofHeight >= 0 && roofHeight <= MAX_ROOF_HEIGHT, "roofHeight must be 0-" + MAX_ROOF_HEIGHT);
        require(minInteriorAir >= 0 && minInteriorAir <= MAX_INTERIOR_AIR, "minInteriorAir must be 0-" + MAX_INTERIOR_AIR);
        require(checkIntervalTicks >= 100 && checkIntervalTicks <= 24000, "checkIntervalTicks must be 100-24000");
        require(fatigueDays >= 0 && fatigueDays <= 30, "fatigueDays must be 0-30");
        require(fatiguedStepPercent >= 10 && fatiguedStepPercent <= 100, "fatiguedStepPercent must be 10-100");
        require(actionsPerProficiencyPercent >= 1 && actionsPerProficiencyPercent <= 10000, "actionsPerProficiencyPercent must be 1-10000");
        require(maxProficiencyPercent >= 100 && maxProficiencyPercent <= 300, "maxProficiencyPercent must be 100-300");
        require(hungerMoralePenalty >= 1 && hungerMoralePenalty <= 100, "hungerMoralePenalty must be 1-100");
        require(homelessMoralePenalty >= 1 && homelessMoralePenalty <= 100, "homelessMoralePenalty must be 1-100");
        require(hazardRadius >= 1 && hazardRadius <= MAX_HAZARD_RADIUS, "hazardRadius must be 1-" + MAX_HAZARD_RADIUS);
        require(lifespanDays == 0 || (lifespanDays >= MIN_LIFESPAN_DAYS && lifespanDays <= MAX_LIFESPAN_DAYS),
            "lifespanDays must be 0 (off) or " + MIN_LIFESPAN_DAYS + "-" + MAX_LIFESPAN_DAYS);
    }

    BedRequirements requirements(int minimumLight, boolean safety) {
        return new BedRequirements(minimumLight, safety, roofHeight, requireEnclosure, minInteriorAir, requireEntrance, hazardRadius);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
