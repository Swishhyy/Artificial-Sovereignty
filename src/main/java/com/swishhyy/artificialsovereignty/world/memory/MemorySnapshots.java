package com.swishhyy.artificialsovereignty.world.memory;

import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Readable long-term snapshots of what a kingdom knows: {@code places.md}, {@code relations.md} and
 * {@code crafting.md}. The kingdom's saved state stays the source of truth; these files are rewritten from it at
 * every save so a person (or a model reading the folder) sees the same knowledge the King works from.
 */
public final class MemorySnapshots {
    private MemorySnapshots() {}

    /** File name to Markdown text; built on the server thread from bounded state, written by the journal thread. */
    public static Map<String, String> build(KingdomState kingdom) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("places.md", places(kingdom));
        files.put("relations.md", relations(kingdom));
        files.put("crafting.md", crafting(kingdom));
        return files;
    }

    static String places(KingdomState kingdom) {
        StringBuilder text = new StringBuilder("# Places\n\n## Named places\n\n");
        GeographyMemory memory = GeographyMemory.of(kingdom);
        memory.places().forEach((name, place) -> text.append("- ").append(name).append(": ").append(place.x()).append(',')
            .append(place.y()).append(',').append(place.z()).append(' ').append(place.dimension())
            .append(place.note() == null || place.note().isBlank() ? "" : " - " + place.note()).append(" (day ").append(place.day()).append(")\n"));
        text.append("\n## Seen\n\n");
        for (Feature feature : memory.features())
            text.append("- ").append(feature.kind.label()).append(feature.detail == null || feature.detail.equals(feature.kind.label()) ? "" : " (" + feature.detail + ")")
                .append(" at ").append(feature.x).append(',').append(feature.y).append(',').append(feature.z).append(' ').append(feature.dimension)
                .append(", first seen day ").append(feature.firstSeenDay).append(", last seen day ").append(feature.lastSeenDay)
                .append(feature.source == null ? "" : ", reported by " + feature.source).append('\n');
        return text.toString();
    }

    static String relations(KingdomState kingdom) {
        StringBuilder text = new StringBuilder("# Relations\n\n## Standings, debts and notes\n\n");
        String standings = kingdom.standings == null ? null : kingdom.standings.render();
        text.append(standings == null ? "(none recorded)" : standings).append("\n\n## Stances\n\n");
        kingdom.government.relationships.forEach((subject, stance) -> text.append("- ").append(subject).append(": ").append(stance).append('\n'));
        text.append("\n## Treaties\n\n");
        for (String treaty : kingdom.civic().treaties.summary(24).split(" \\| ")) if (!treaty.isBlank()) text.append("- ").append(treaty).append('\n');
        text.append("\n## Players\n\n").append(kingdom.civic().reputation.summary(64, 6)).append('\n');
        return text.toString();
    }

    static String crafting(KingdomState kingdom) {
        StringBuilder text = new StringBuilder("# Crafting\n\nHow each item was made by a citizen, or what a recipe lookup said.\n\n");
        kingdom.recipeBook().entries().forEach((item, how) -> text.append("- ").append(item).append(": ").append(how).append('\n'));
        return text.toString();
    }
}
