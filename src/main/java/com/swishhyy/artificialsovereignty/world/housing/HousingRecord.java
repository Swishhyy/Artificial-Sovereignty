package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.ArrayList;
import java.util.List;

/** A kingdom's latest bed census and recent housing problems, refreshed by the housing check. Minecraft-free. */
public final class HousingRecord {
    static final int MAX_PROBLEMS = 6;
    static final int MAX_PROBLEM_CHARACTERS = 160;

    /** Beds whose foot lies near the King at the last check; -1 when the King was not loaded. */
    public int bedsNearKing = -1;
    public int freeValidBeds;
    public int invalidBeds;
    public long censusDay = -1;
    public List<String> problems = new ArrayList<>();
    /** Per-citizen fatigue, morale and proficiency; rebuilt on every check, so not saved. */
    public transient String conditions = "";

    public void census(long day, int beds, int free, int invalid) {
        censusDay = day;
        bedsNearKing = beds;
        freeValidBeds = free;
        invalidBeds = invalid;
    }

    public void problem(long day, String text) {
        if (problems == null) problems = new ArrayList<>();
        problems.add("day " + day + ": " + (text.length() > MAX_PROBLEM_CHARACTERS ? text.substring(0, MAX_PROBLEM_CHARACTERS) : text));
        while (problems.size() > MAX_PROBLEMS) problems.removeFirst();
    }

    /** The King-facing housing summary; homeless and housed counts are live. */
    public String render(List<CitizenState> workers) {
        int homeless = (int) workers.stream().filter(worker -> worker.bed == null).count();
        int housed = workers.size() - homeless;
        StringBuilder text = new StringBuilder().append(housed).append(" citizens housed, ").append(homeless).append(" homeless");
        if (censusDay < 0 || bedsNearKing < 0) text.append("; no bed census yet (King not loaded at the last check)");
        else text.append("; beds near you on day ").append(censusDay).append(": ").append(bedsNearKing).append(" total, ")
            .append(freeValidBeds).append(" free and valid, ").append(invalidBeds).append(" fail the housing rules");
        if (problems != null && !problems.isEmpty()) text.append("; recent problems: ").append(String.join(" | ", problems));
        return text.toString();
    }
}
