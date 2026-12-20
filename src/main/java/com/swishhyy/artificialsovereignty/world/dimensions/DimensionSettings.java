package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Server-owned rules for kingdoms outside their home dimension, stored in
 * config/artificial-sovereignty/dimensions.json. Missing keys take their defaults so older files keep loading.
 *
 * @param foreignEdits        where citizens may edit blocks in dimensions other than the kingdom's home:
 *                            "none", "near_portals" (within outpostRadius of a portal the kingdom has travelled
 *                            through in that dimension) or "anywhere". Protected areas and other claims still apply.
 * @param outpostRadius       horizontal radius around a traversed portal for "near_portals".
 * @param endPortalFrames     whether citizens may insert eyes of ender into end portal frames outside their claim.
 * @param portalBlocks        extra block ids (e.g. modded portals) that use_portal walks into, beyond the
 *                            vanilla #minecraft:portals tag.
 * @param netherPortalDimensions dimensions in which light_portal may ignite an obsidian frame.
 */
public record DimensionSettings(String foreignEdits, Integer outpostRadius, Boolean endPortalFrames,
                                List<String> portalBlocks, List<String> netherPortalDimensions)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/dimensions.json";
    public static final String NONE = "none";
    public static final String NEAR_PORTALS = "near_portals";
    public static final String ANYWHERE = "anywhere";
    public static final int DEFAULT_OUTPOST_RADIUS = 96;
    public static final int MAX_OUTPOST_RADIUS = 1024;
    public static final int MAX_PORTAL_BLOCKS = 32;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    // shortcut: one process-wide value set by the game on load/reload; primitives have no game access.
    private static volatile DimensionSettings active = defaults();

    public DimensionSettings {
        if (foreignEdits == null) foreignEdits = NEAR_PORTALS;
        if (outpostRadius == null) outpostRadius = DEFAULT_OUTPOST_RADIUS;
        if (endPortalFrames == null) endPortalFrames = true;
        portalBlocks = portalBlocks == null ? List.of() : List.copyOf(portalBlocks);
        netherPortalDimensions = netherPortalDimensions == null
            ? List.of("minecraft:overworld", "minecraft:the_nether") : List.copyOf(netherPortalDimensions);
    }

    public static DimensionSettings defaults() {
        return new DimensionSettings(null, null, null, null, null);
    }

    public static DimensionSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, DimensionSettings.class, DimensionSettings::defaults);
    }

    public static DimensionSettings active() {
        return active;
    }

    public static void activate(DimensionSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (!List.of(NONE, NEAR_PORTALS, ANYWHERE).contains(foreignEdits))
            throw new IllegalArgumentException("foreignEdits must be none, near_portals or anywhere");
        if (outpostRadius < 1 || outpostRadius > MAX_OUTPOST_RADIUS)
            throw new IllegalArgumentException("outpostRadius must be 1-" + MAX_OUTPOST_RADIUS);
        if (portalBlocks.size() > MAX_PORTAL_BLOCKS) throw new IllegalArgumentException("portalBlocks allows at most " + MAX_PORTAL_BLOCKS);
        for (String id : portalBlocks)
            if (id == null || !ID.matcher(id).matches()) throw new IllegalArgumentException("portalBlocks entry " + id + " must be namespace:path");
        for (String id : netherPortalDimensions)
            if (id == null || !ID.matcher(id).matches()) throw new IllegalArgumentException("netherPortalDimensions entry " + id + " must be namespace:path");
    }

    /**
     * Whether a kingdom may edit at (x, z) in a dimension that is not its home, given the portals it remembers.
     * Minecraft-free so the outpost rule stays unit-testable.
     */
    public boolean allowsForeignEdit(PortalMemory portals, String dimension, int x, int z) {
        return switch (foreignEdits) {
            case ANYWHERE -> true;
            case NEAR_PORTALS -> portals.portals().stream().anyMatch(portal -> portal.dimension.equals(dimension)
                && portal.destination != null && Math.abs(portal.x - x) <= outpostRadius && Math.abs(portal.z - z) <= outpostRadius);
            default -> false;
        };
    }
}
