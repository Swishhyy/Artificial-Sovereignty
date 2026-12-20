package com.swishhyy.artificialsovereignty.behavior;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The last few published graphs of each template, so a King can roll back a revision that performs worse. */
public final class TemplateHistory {
    public static final int KEPT_VERSIONS = 5;

    /** @param summary the version's work totals once it was replaced; null while live or in older saves. */
    public record Version(int number, BehaviorMachine machine, String summary) {
        public Version(int number, BehaviorMachine machine) {
            this(number, machine, null);
        }
    }

    private Map<String, List<Version>> versions = new HashMap<>();

    /** Records the graph as the template's live version and returns its number; republishing an identical graph is a no-op. */
    public int publish(BehaviorMachine machine) {
        List<Version> history = versions().computeIfAbsent(machine.id(), ignored -> new ArrayList<>());
        if (!history.isEmpty() && history.getLast().machine().equals(machine)) return history.getLast().number();
        int number = history.isEmpty() ? 1 : history.getLast().number() + 1;
        history.add(new Version(number, machine));
        while (history.size() > KEPT_VERSIONS) history.removeFirst();
        return number;
    }

    /** Live version number, or 0 when the template has no recorded history (for example, from an older save). */
    public int current(String id) {
        List<Version> history = versions().get(id);
        return history == null || history.isEmpty() ? 0 : history.getLast().number();
    }

    public BehaviorMachine version(String id, int number) {
        List<Version> history = versions().getOrDefault(id, List.of());
        return history.stream().filter(v -> v.number() == number).map(Version::machine).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Template " + id + " has no version " + number
                + "; kept versions: " + history.stream().map(Version::number).toList()));
    }

    /** Renumbers a template's only recorded version, so migrated templates keep their old revision number. */
    public void continueFrom(String id, int revision) {
        List<Version> history = versions().get(id);
        if (history == null || history.size() != 1 || revision <= history.getFirst().number()) return;
        history.set(0, new Version(revision, history.getFirst().machine()));
    }

    /** Keeps a replaced version's work totals so the King can compare it with later versions. */
    public void summarize(String id, int number, String summary) {
        List<Version> history = versions().get(id);
        if (history == null) return;
        history.replaceAll(version -> version.number() == number ? new Version(number, version.machine(), summary) : version);
    }

    /** The recorded totals of a kept version, or null when it has none (live, never ran, or from an older save). */
    public String summary(String id, int number) {
        return versions().getOrDefault(id, List.of()).stream().filter(v -> v.number() == number)
            .findFirst().map(Version::summary).orElse(null);
    }

    /** Kept versions of a template, oldest first; empty when it has no recorded history. */
    public List<Version> versions(String id) {
        return List.copyOf(versions().getOrDefault(id, List.of()));
    }

    public void forget(String id) {
        versions().remove(id);
    }

    private Map<String, List<Version>> versions() {
        if (versions == null) versions = new HashMap<>();
        return versions;
    }
}
