package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.ArrayList;
import java.util.List;

/** A kingdom's latest bed census and recent housing problems, refreshed by the housing check. Minecraft-free. */
public final class HousingRecord {
    static final int MAX_PROBLEMS = 6;
    static final int MAX_PROBLEM_CHARACTERS = 160;
    static final int MAX_LISTED_HOMELESS = 8;
    static final int MAX_ALARM_REASON = 120;
    static final int TICKS_PER_SECOND = 20;

    /** Beds whose foot lies near the King at the last check; -1 when the King was not loaded. */
    public int bedsNearKing = -1;
    public int freeValidBeds;
    public int invalidBeds;
    public long censusDay = -1;
    public List<String> problems = new ArrayList<>();
    /** Per-citizen fatigue, morale and proficiency; rebuilt on every check, so not saved. */
    public transient String conditions = "";
    /** Game time the kingdom alarm lasts until (0 = never raised), who raised it and why. */
    public long alarmUntil;
    public String alarmReason = "";
    /** Last game day a housing_request event was raised, so a lasting shortage is reported once a day. */
    public long housingRequestDay = -1;
    /** Last game day personal traits were updated, so loyalty changes once a day. */
    public long traitsDay = -1;

    public void census(long day, int beds, int free, int invalid) {
        censusDay = day;
        bedsNearKing = beds;
        freeValidBeds = free;
        invalidBeds = invalid;
    }

    public void raiseAlarm(long now, long ticks, String reason) {
        alarmUntil = Math.max(alarmUntil, now + ticks);
        alarmReason = reason.length() > MAX_ALARM_REASON ? reason.substring(0, MAX_ALARM_REASON) : reason;
    }

    public void clearAlarm() {
        alarmUntil = 0;
        alarmReason = "";
    }

    public boolean alarmActive(long now) {
        return now < alarmUntil;
    }

    /** The alarm line for the King, or null when no alarm is raised. */
    public String renderAlarm(long now) {
        if (!alarmActive(now)) return null;
        return "RAISED (" + (alarmUntil - now) / TICKS_PER_SECOND + " s left): " + alarmReason
            + "; citizens see it with check_condition condition=alarm";
    }

    /** Beds still missing for homeless citizens at the last census; 0 when every homeless citizen could move in. */
    public int shortage(List<CitizenState> workers) {
        long homeless = workers.stream().filter(worker -> worker.bed == null).count();
        return censusDay < 0 || bedsNearKing < 0 ? (int) homeless : (int) Math.max(0, homeless - freeValidBeds);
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
        if (homeless > 0) text.append(" ").append(workers.stream().filter(worker -> worker.bed == null).limit(MAX_LISTED_HOMELESS)
            .map(worker -> worker.uuid == null || worker.uuid.length() < 8 ? String.valueOf(worker.uuid) : worker.uuid.substring(0, 8)).toList());
        if (censusDay < 0 || bedsNearKing < 0) text.append("; no bed census yet (King not loaded at the last check)");
        else text.append("; beds near you on day ").append(censusDay).append(": ").append(bedsNearKing).append(" total, ")
            .append(freeValidBeds).append(" free and valid, ").append(invalidBeds).append(" fail the housing rules");
        int shortage = shortage(workers);
        if (shortage > 0) text.append("; housing shortage: ").append(shortage).append(" more valid beds needed for the homeless");
        if (problems != null && !problems.isEmpty()) text.append("; recent problems: ").append(String.join(" | ", problems));
        if (homeless > 0) text.append("; homeless citizens move into a free valid bed within ").append(BedRules.SEARCH_RADIUS)
            .append(" blocks of where they stand, on land you may edit");
        return text.toString();
    }
}
