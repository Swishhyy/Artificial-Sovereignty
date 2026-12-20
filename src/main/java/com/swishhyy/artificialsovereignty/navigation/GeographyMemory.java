package com.swishhyy.artificialsovereignty.navigation;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * A kingdom's bounded knowledge of places it named and features its entities saw. Named places
 * have their own cap so discoveries never evict them.
 */
public final class GeographyMemory {
    public static final int MAX_PLACES = 32;
    public static final int MAX_FEATURES = 96;
    public static final long STALE_AFTER_DAYS = 7;
    /** Notes are shortened when rendered so named places cannot crowd features out of the King's view. */
    private static final int RENDERED_NOTE = 24;
    private static final String DEFAULT_DIMENSION = "minecraft:overworld";
    /** Route starts this close together count as the same origin, so repeated trips from one base merge. */
    private static final int ROUTE_ORIGIN_GRID = 16;

    private Map<String, Place> places = new TreeMap<>();
    private List<Feature> features = new ArrayList<>();

    /** The kingdom's memory, created when absent (saves from before this field, or an explicit null). */
    public static GeographyMemory of(KingdomState kingdom) {
        if (kingdom.geography == null) kingdom.geography = new GeographyMemory();
        if (kingdom.geography.places == null) kingdom.geography.places = new TreeMap<>();
        if (kingdom.geography.features == null) kingdom.geography.features = new ArrayList<>();
        return kingdom.geography;
    }

    public Map<String, Place> places() {
        return Collections.unmodifiableMap(places);
    }

    public List<Feature> features() {
        return Collections.unmodifiableList(features);
    }

    public void name(String name, Place place) {
        if (!places.containsKey(name) && places.size() >= MAX_PLACES)
            throw new IllegalArgumentException("Place limit " + MAX_PLACES + " reached");
        places.put(name, place);
    }

    public boolean forget(String name) {
        return places.remove(name) != null;
    }

    /** Records a sighting, merging with a nearby remembered feature of the same kind and detail. Returns true if new. */
    public boolean observe(FeatureKind kind, String detail, int x, int y, int z, String dimension, long day) {
        for (Feature feature : features) {
            if (feature.sameAs(kind, detail, x, z, dimension)) {
                feature.see(x, y, z, day);
                return false;
            }
        }
        add(new Feature(kind, detail, x, y, z, dimension, day));
        return true;
    }

    /** Remembers a route the kingdom's citizen completed, keyed by roughly where it started. */
    public void recordRoute(Point from, int x, int y, int z, String dimension, long day) {
        observe(FeatureKind.ROUTE, "from " + Math.round(from.x() / (double) ROUTE_ORIGIN_GRID) * ROUTE_ORIGIN_GRID + ","
            + Math.round(from.z() / (double) ROUTE_ORIGIN_GRID) * ROUTE_ORIGIN_GRID, x, y, z, dimension, day);
    }

    /** The kingdom's own (not reported) sightings of the given kinds, freshest first, for sharing with another King. */
    public List<Feature> ownSightings(Set<FeatureKind> kinds, int limit) {
        return features.stream().filter(f -> f.source == null && kinds.contains(f.kind))
            .sorted(Comparator.<Feature>comparingLong(f -> f.lastSeenDay).reversed()).limit(limit).toList();
    }

    /**
     * Stores features another King reported. A report never overrides something this kingdom saw more
     * recently; it only fills gaps or refreshes older knowledge. Returns how many were new.
     */
    public int receive(List<Feature> reports, String reporter) {
        int added = 0;
        for (Feature report : reports) {
            Feature known = features.stream().filter(f -> f.sameAs(report.kind, report.detail, report.x, report.z, report.dimension))
                .findFirst().orElse(null);
            if (known == null) {
                add(Feature.reported(report, reporter));
                added++;
            } else if (known.lastSeenDay < report.lastSeenDay) {
                known.see(report.x, report.y, report.z, report.lastSeenDay);
                known.source = reporter;
            }
        }
        return added;
    }

    private void add(Feature feature) {
        if (features.size() >= MAX_FEATURES)
            features.remove(features.stream().min(Comparator.<Feature>comparingLong(f -> f.lastSeenDay)
                .thenComparingInt(f -> f.sightings)).orElseThrow());
        features.add(feature);
    }

    /**
     * Forgets features inside a region the kingdom just looked at that are no longer there. Ores and
     * logs that vanished leave a depleted extraction site behind. Returns how many were forgotten.
     */
    public int forgetMissing(String dimension, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                             Predicate<Feature> stillPresent, long day) {
        List<Feature> gone = features.stream().filter(f -> f.dimension.equals(dimension)
            && f.x >= minX && f.x <= maxX && f.y >= minY && f.y <= maxY && f.z >= minZ && f.z <= maxZ
            && !stillPresent.test(f)).toList();
        features.removeAll(gone);
        for (Feature f : gone)
            if (f.kind == FeatureKind.ORE || f.kind == FeatureKind.FOREST)
                observe(FeatureKind.EXTRACTION, "depleted " + f.detail, f.x, f.y, f.z, f.dimension, day);
        return gone.size();
    }

    /**
     * The closest fresh remembered feature for "kind" or "kind:detail" (e.g. forest, water, ore:iron) in the
     * dimension, by horizontal distance from x,z; null if none is known. Danger zones are never a destination.
     */
    public Feature nearest(String query, String dimension, int x, int z, long today) {
        String[] parts = query.strip().toLowerCase(java.util.Locale.ROOT).split(":", 2);
        FeatureKind kind;
        try {
            kind = FeatureKind.valueOf(parts[0].toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("nearest must be one of " + NEAREST_KINDS + ", optionally :detail (e.g. ore:iron)");
        }
        if (!NEAREST_KINDS.contains(parts[0])) throw new IllegalArgumentException("nearest must be one of " + NEAREST_KINDS);
        Feature best = null;
        long bestDistance = Long.MAX_VALUE;
        for (Feature feature : features()) {
            if (feature.kind != kind || !dimension.equals(feature.dimension) || isStale(feature.lastSeenDay, today)) continue;
            if (parts.length > 1 && (feature.detail == null || !feature.detail.contains(parts[1]))) continue;
            long dx = feature.x - x, dz = feature.z - z, distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = feature;
            }
        }
        return best;
    }

    /** Feature kinds a worker may be sent to with travel nearest=KIND. */
    public static final Set<String> NEAREST_KINDS = Set.of("forest", "water", "ore", "farmland", "settlement", "cave",
        "structure", "extraction");

    public static boolean isStale(long observedDay, long today) {
        return today - observedDay > STALE_AFTER_DAYS;
    }

    /** Compact text for the King: named places first, then features freshest first. */
    public String render(long today) {
        StringBuilder text = new StringBuilder();
        if (!places.isEmpty()) {
            text.append("places: ");
            places.forEach((name, p) -> text.append(name).append(' ').append(p.x()).append(',').append(p.y()).append(',')
                .append(p.z()).append(dimensionSuffix(p.dimension()))
                .append(p.note() == null || p.note().isBlank() ? "" : " \"" + p.note().substring(0, Math.min(RENDERED_NOTE, p.note().length())) + "\"")
                .append(" named ").append(today - p.day()).append("d ago; "));
        }
        if (!features.isEmpty()) {
            text.append("features seen: ");
            features.stream().sorted(Comparator.<Feature>comparingLong(f -> f.lastSeenDay).reversed()).forEach(f ->
                text.append(f.kind.label()).append(f.detail.equals(f.kind.label()) ? "" : " " + f.detail).append(' ')
                    .append(f.x).append(',').append(f.y).append(',').append(f.z).append(dimensionSuffix(f.dimension))
                    .append(" seen ").append(today - f.lastSeenDay).append("d ago")
                    .append(isStale(f.lastSeenDay, today) ? " (stale)" : "")
                    .append(f.source == null ? "" : " (reported by " + f.source + ")").append("; "));
        }
        return text.toString().strip();
    }

    private static String dimensionSuffix(String dimension) {
        return DEFAULT_DIMENSION.equals(dimension) ? "" : " in " + dimension.substring(dimension.indexOf(':') + 1);
    }
}
