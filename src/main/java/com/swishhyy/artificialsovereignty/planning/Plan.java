package com.swishhyy.artificialsovereignty.planning;

import java.util.ArrayList;
import java.util.List;

/** A King's standing plan: a goal and ordered steps it carries out over many reviews. Saved with the kingdom. */
public final class Plan {
    public String goal;
    public List<String> steps = new ArrayList<>();
    public List<Boolean> done = new ArrayList<>();
    public long setDay;

    /** Shown while a King has no plan, so it sees what a plan's steps look like. */
    public static final String EXAMPLES = """
        None yet. Set one with the plan field: a goal and the concrete steps to reach it, worked through over many reviews. Examples:
        Goal "house for two beds": clear and level a spot (prepare_site); foundation, walls, roof (build_project);
          door and windows; torches and two beds inside; register it and recruit.
        Goal "a flock of sheep": find two sheep; carry wheat; lure them home (lure, check they follow); build a pen;
          breed them (breed); hunt the extras with keep=4 for wool and mutton; keep breeding.
        """;

    /** The plan as the King reads it at each review, the next open step marked. */
    public String render() {
        StringBuilder text = new StringBuilder("Goal: ").append(goal).append(" (set day ").append(setDay).append(")\n");
        boolean nextMarked = false;
        for (int i = 0; i < steps.size(); i++) {
            boolean finished = i < done.size() && done.get(i);
            text.append(finished ? "[x] " : "[ ] ").append(i + 1).append(". ").append(steps.get(i));
            if (!finished && !nextMarked) {
                text.append("  <- next: set up the jobs, assignments and buildings it needs now");
                nextMarked = true;
            }
            text.append('\n');
        }
        if (!nextMarked) text.append("Every step is done: set a new plan.\n");
        return text.toString();
    }
}
