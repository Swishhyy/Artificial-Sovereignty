package com.swishhyy.artificialsovereignty.library;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Ready-made jobs and buildings a King may adopt by name instead of writing them from scratch. They are an
 * optional menu, never assigned automatically. The mod ships them; on first start they are copied to
 * config/artificial-sovereignty/library/ (an existing file is never overwritten) where administrators can edit,
 * delete or add entries. A file that fails the same validation a King's own design faces is skipped and logged.
 */
public final class StarterLibrary {
    public record Job(String summary, BehaviorMachine machine) {}
    public record Building(String summary, Blueprint blueprint) {}

    public static final String FOLDER = "library";
    private static final String INDEX = "/library/index.txt";
    private static final int MAX_SUMMARY = 160;
    private static final int MAX_ENTRIES = 64;
    private static final Gson GSON = new Gson();

    private static volatile StarterLibrary active = new StarterLibrary(Map.of(), Map.of());

    private final Map<String, Job> jobs;
    private final Map<String, Building> buildings;

    public StarterLibrary(Map<String, Job> jobs, Map<String, Building> buildings) {
        this.jobs = Map.copyOf(jobs);
        this.buildings = Map.copyOf(buildings);
    }

    public static StarterLibrary active() {
        return active;
    }

    public Map<String, Job> jobs() {
        return jobs;
    }

    public Map<String, Building> buildings() {
        return buildings;
    }

    /** Copies missing shipped entries into {@code configDirectory}/library, then loads and activates that folder. */
    public static void install(Path configDirectory) {
        Path dir = configDirectory.resolve(FOLDER);
        try {
            for (String entry : bundledIndex()) {
                Path target = dir.resolve(entry);
                if (Files.exists(target)) continue;
                try (InputStream in = StarterLibrary.class.getResourceAsStream("/library/" + entry)) {
                    if (in == null) continue;
                    Files.createDirectories(target.getParent());
                    Files.copy(in, target);
                }
            }
        } catch (IOException failure) {
            ArtificialSovereignty.LOGGER.warn("Could not copy the starter library to {}", dir, failure);
        }
        active = load(dir);
    }

    /** Every valid entry under dir/jobs and dir/buildings; invalid files are logged and skipped. */
    public static StarterLibrary load(Path dir) {
        Map<String, Job> jobs = new LinkedHashMap<>();
        Map<String, Building> buildings = new LinkedHashMap<>();
        for (Path file : files(dir.resolve("jobs"))) {
            try {
                JsonObject tree = read(file);
                String summary = summary(tree);
                BehaviorMachine machine = BehaviorMachine.parse(tree.toString());
                if (jobs.size() < MAX_ENTRIES) jobs.put(machine.id(), new Job(summary, machine));
            } catch (RuntimeException | IOException invalid) {
                ArtificialSovereignty.LOGGER.warn("Skipping library job {}: {}", file.getFileName(), invalid.getMessage());
            }
        }
        for (Path file : files(dir.resolve("buildings"))) {
            try {
                JsonObject tree = read(file);
                String summary = summary(tree);
                Blueprint blueprint = GSON.fromJson(tree, Blueprint.class);
                Blueprint.validate(blueprint);
                if (buildings.size() < MAX_ENTRIES) buildings.put(blueprint.id(), new Building(summary, blueprint));
            } catch (RuntimeException | IOException invalid) {
                ArtificialSovereignty.LOGGER.warn("Skipping library building {}: {}", file.getFileName(), invalid.getMessage());
            }
        }
        return new StarterLibrary(jobs, buildings);
    }

    /** One short line per entry for the King's prompt: name, the values it takes, and what it does. */
    public String catalog() {
        if (jobs.isEmpty() && buildings.isEmpty()) return "";
        StringBuilder out = new StringBuilder("jobs: ");
        jobs.forEach((id, job) -> out.append(id).append(job.machine().parametersOrEmpty().keySet()).append(" ").append(job.summary()).append(" | "));
        out.append("buildings: ");
        buildings.forEach((id, building) -> out.append(id).append(building.blueprint().paramsOrEmpty().keySet()).append(" ").append(building.summary()).append(" | "));
        return out.toString();
    }

    static List<String> bundledIndex() throws IOException {
        try (InputStream in = StarterLibrary.class.getResourceAsStream(INDEX)) {
            if (in == null) return List.of();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        }
    }

    private static List<Path> files(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> listing = Files.list(dir)) {
            return listing.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        } catch (IOException failure) {
            ArtificialSovereignty.LOGGER.warn("Could not list library folder {}", dir, failure);
            return new ArrayList<>();
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** Removes and returns the library-only "summary" so the rest parses like a King's own design. */
    private static String summary(JsonObject tree) {
        String summary = tree.has("summary") ? tree.remove("summary").getAsString() : "";
        return summary.length() > MAX_SUMMARY ? summary.substring(0, MAX_SUMMARY) : summary;
    }
}
