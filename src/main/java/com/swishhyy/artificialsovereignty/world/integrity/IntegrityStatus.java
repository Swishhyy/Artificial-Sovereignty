package com.swishhyy.artificialsovereignty.world.integrity;

import java.util.ArrayList;
import java.util.List;

/**
 * What the current world session had to recover or repair, for {@code /sovereignty status} and the
 * admin panel. Reset whenever a world starts; the counts are per session, the journals keep details.
 */
public final class IntegrityStatus {
    private static final int MAX_NOTE = 300;

    private String recovery;
    private String inactive;
    private int rosterRepairs;
    private int rosterUnresolved;
    private int orphanKings;
    private int rolledBack;

    public void reset() {
        recovery = null;
        inactive = null;
        rosterRepairs = 0;
        rosterUnresolved = 0;
        orphanKings = 0;
        rolledBack = 0;
    }

    /** The save could not be read and no backup loaded, so the mod does nothing in this world. */
    public void inactive(String reason) {
        inactive = clip(reason == null ? "unknown error" : reason);
    }

    /** The save was replaced by a backup or recreated; {@code note} explains which. */
    public void recovered(String note) {
        recovery = clip(note);
    }

    public void roster(List<RosterValidator.Finding> findings) {
        for (var finding : findings) {
            if (finding.category().equals("roster_repaired")) rosterRepairs++;
            else rosterUnresolved++;
        }
    }

    public void orphanKingRetired() {
        orphanKings++;
    }

    public void decisionRolledBack() {
        rolledBack++;
    }

    /** Lines for the status command; empty when the session needed no recovery or repair. */
    public List<String> lines(long droppedJournalLines) {
        List<String> lines = new ArrayList<>();
        if (inactive != null) lines.add("INACTIVE for this world: the save could not be loaded and no backup loaded ("
            + inactive + "). Nothing is simulated or saved, so the files on disk are untouched; restore a valid save and restart.");
        if (recovery != null) lines.add("Recovered at load: " + recovery);
        if (rosterRepairs > 0) lines.add("Roster repairs at load: " + rosterRepairs + " invalid or duplicate citizen entries removed (see each kingdom's journal).");
        if (rosterUnresolved > 0) lines.add("Roster problems needing an administrator: " + rosterUnresolved + " (malformed or shared King UUIDs; see journals).");
        if (orphanKings > 0) lines.add("Orphaned King villagers retired: " + orphanKings);
        if (rolledBack > 0) lines.add("Decisions rolled back after a failure while applying: " + rolledBack);
        if (droppedJournalLines > 0) lines.add("Journal lines dropped because the disk fell behind: " + droppedJournalLines);
        return lines;
    }

    /** One line for the admin panel overview. */
    public String summary(long droppedJournalLines) {
        List<String> lines = lines(droppedJournalLines);
        return lines.isEmpty() ? "clean load, no repairs" : String.join(" | ", lines);
    }

    private static String clip(String text) {
        return text.length() > MAX_NOTE ? text.substring(0, MAX_NOTE) : text;
    }
}
