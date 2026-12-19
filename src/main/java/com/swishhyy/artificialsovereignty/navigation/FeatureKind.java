package com.swishhyy.artificialsovereignty.navigation;

import java.util.Locale;
import java.util.Set;

/** Notable things an explorer can see, classified from block IDs so the rules stay Minecraft-free. */
public enum FeatureKind {
    FOREST(24), WATER(24), ORE(8), FARMLAND(16), SETTLEMENT(24), DANGER(16), CLAIM(64),
    /** Open space underground, recorded by miners and cave explorers rather than classified from a block. */
    CAVE(24), STRUCTURE(16), ROUTE(8), EXTRACTION(8), CIVILIZATION(48);

    private static final Set<String> DANGEROUS = Set.of("lava", "fire", "soul_fire", "cactus", "magma_block",
        "campfire", "soul_campfire", "powder_snow", "wither_rose", "sweet_berry_bush");
    /** Blocks only generated structures (dungeons, trial chambers, ruins, strongholds) contain. */
    private static final Set<String> STRUCTURAL = Set.of("spawner", "trial_spawner", "vault", "end_portal_frame",
        "suspicious_sand", "suspicious_gravel");
    /** Detail of a DANGER feature recorded for a drop too high to walk down safely. */
    public static final String CLIFF = "cliff";
    FOREST(24), WATER(24), ORE(8), FARMLAND(16), SETTLEMENT(24), DANGER(16), CLAIM(64), STRUCTURE(48);

    private static final Set<String> DANGEROUS = Set.of("lava", "fire", "soul_fire", "cactus", "magma_block",
        "campfire", "soul_campfire", "powder_snow", "wither_rose", "sweet_berry_bush");
    /** Blocks that only generate as part of a structure, named by what a player would recognise them as. */
    private static final java.util.Map<String, String> STRUCTURE_BLOCKS = java.util.Map.of(
        "nether_bricks", "fortress", "nether_brick_fence", "fortress", "gilded_blackstone", "bastion",
        "end_portal_frame", "end_portal_frame", "purpur_block", "end_city", "purpur_pillar", "end_city",
        "spawner", "spawner", "crying_obsidian", "ruined_portal");

    /** Sightings of the same kind and detail closer than this merge into one remembered feature. */
    public final int mergeRadius;

    FeatureKind(int mergeRadius) {
        this.mergeRadius = mergeRadius;
    }

    /** Kind for a block ID such as "minecraft:oak_log", or null if the block is not notable. */
    public static FeatureKind classify(String blockId) {
        String path = blockId.substring(blockId.indexOf(':') + 1);
        if (DANGEROUS.contains(path)) return DANGER;
        if (STRUCTURE_BLOCKS.containsKey(path) && blockId.startsWith("minecraft:")) return STRUCTURE;
        if (path.endsWith("_ore") || path.equals("ancient_debris")) return ORE;
        if (path.endsWith("_log") && !path.startsWith("stripped_")) return FOREST;
        if (path.equals("water")) return WATER;
        if (path.equals("farmland")) return FARMLAND;
        if (path.endsWith("_bed") || path.equals("bell")) return SETTLEMENT;
        if (STRUCTURAL.contains(path)) return STRUCTURE;
        return null;
    }

    public static boolean isDangerous(String blockId) {
        return classify(blockId) == DANGER;
    }

    /** Distinguishes features of one kind: the block for ores, logs and hazards; the kind otherwise. */
    public static String detail(FeatureKind kind, String blockId) {
        return switch (kind) {
            case ORE, FOREST, DANGER, STRUCTURE -> blockId.startsWith("minecraft:") ? blockId.substring(10) : blockId;
            case ORE, FOREST, DANGER -> blockId.startsWith("minecraft:") ? blockId.substring(10) : blockId;
            case STRUCTURE -> STRUCTURE_BLOCKS.get(blockId.substring(blockId.indexOf(':') + 1));
            default -> kind.label();
        };
    }

    /**
     * Whether the feature is a block that a later look at its position can confirm. Others (caves,
     * claims, routes, depleted sites, foreign citizens, cliffs) only age out or are rechecked their own way.
     */
    public static boolean isBlockFeature(FeatureKind kind, String detail) {
        return switch (kind) {
            case FOREST, WATER, ORE, FARMLAND, SETTLEMENT, STRUCTURE -> true;
            case DANGER -> !CLIFF.equals(detail);
            default -> false;
        };
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
