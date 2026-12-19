package com.swishhyy.artificialsovereignty.behavior;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The last few published graphs of each template, so a King can roll back a revision that performs worse. */
public final class TemplateHistory {
    public static final int KEPT_VERSIONS = 5;

    public record Version(int number, BehaviorMachine machine) {}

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
