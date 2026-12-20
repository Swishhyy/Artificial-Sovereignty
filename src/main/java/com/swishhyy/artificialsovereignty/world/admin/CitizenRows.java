package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One citizen for the panel: identity and rank from the kingdom's own records, its assignment and
 * running action, housing, recent failures, and what can be read from its entity when it is loaded.
 */
final class CitizenRows {
    static final String UNLOADED = "unloaded";
    private static final int MAX_FAILURES = 3;

    private CitizenRows() {}

    static Row row(String kingId, CitizenState citizen, KingdomState kingdom, AdminWorld world) {
        Map<String, String> entity = world.citizenEntity(citizen.uuid);
        Management management = kingdom.management();
        var fields = new LinkedHashMap<String, String>();
        fields.put("name", NameTags.citizen(com.swishhyy.artificialsovereignty.world.identity.TagText.realm(kingId, kingdom), citizen.uuid, citizen.givenName));
        fields.put("uuid", citizen.uuid);
        fields.put("appearance", AppearanceRole.of(false, citizen.title).name().toLowerCase(java.util.Locale.ROOT));
        fields.put("title", citizen.title);
        fields.put("rank", rank(management, citizen.uuid));
        String department = management.departmentOf(citizen.uuid);
        if (department != null) fields.put("managers", String.join(" ", management.departments.get(department).officers));
        fields.put("job", citizen.template == null ? "none" : citizen.template);
        fields.put("state", citizen.completed ? "stopped" : citizen.interpreter == null ? "idle" : citizen.interpreter.currentState());
        if (citizen.currentAction != null) fields.put("action", citizen.currentAction + " (" + citizen.actionTicks + " steps)");
        if (citizen.targetBlock != null) fields.put("target", target(citizen.targetBlock));
        var task = management.heldBy(citizen.uuid);
        if (task != null) fields.put("task", task.id);
        if (entity != null) {
            fields.put("position", entity.getOrDefault("position", ""));
            fields.put("health", entity.getOrDefault("health", ""));
            fields.put("equipment", entity.getOrDefault("equipment", ""));
        }
        fields.put("inventory", entity == null ? UNLOADED : entity.getOrDefault("inventory", ""));
        fields.put("hunger days", Integer.toString(citizen.hungerDays));
        fields.put("bed", citizen.bed == null ? "homeless" : bed(citizen));
        if (citizen.lastSleptDay >= 0) fields.put("last slept", "day " + citizen.lastSleptDay);
        String failures = failures(kingdom, citizen, management);
        if (!failures.isEmpty()) fields.put("recent failures", failures);
        return AdminSnapshotBuilder.row(citizen.uuid, citizen.title + " " + com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName),
            fields, Map.of());
    }

    /** "officer of D", "member of D" or "unassigned", from the King's department records. */
    static String rank(Management management, String uuid) {
        for (var entry : management.departments.entrySet()) {
            Department department = entry.getValue();
            if (department.officers.contains(uuid)) return "officer of " + entry.getKey();
            if (department.members.contains(uuid)) return "member of " + entry.getKey();
        }
        return "unassigned";
    }

    /** A bed record is the packed foot position as text, as the housing code stores it. */
    private static String bed(CitizenState citizen) {
        try {
            return target(Long.parseLong(citizen.bed.trim())) + (citizen.bedDimension == null ? "" : " " + citizen.bedDimension);
        } catch (NumberFormatException malformed) {
            return "unreadable record";
        }
    }

    /** Coordinates of a packed block position (the BlockPos long layout: 26 bits x, 26 bits z, 12 bits y). */
    static String target(long packed) {
        int x = (int) (packed >> 38);
        int y = (int) (packed << 52 >> 52);
        int z = (int) (packed << 26 >> 38);
        return x + "," + y + "," + z;
    }

    /** The states this citizen's template fails in most, and task-board failures naming the citizen. */
    private static String failures(KingdomState kingdom, CitizenState citizen, Management management) {
        var parts = new java.util.ArrayList<String>();
        var report = citizen.template == null ? null : kingdom.reports.get(citizen.template);
        if (report != null && !report.failedStates().isEmpty())
            parts.add("template states " + report.failedStates());
        List<String> board = management.recentFailures.stream().filter(line -> line.contains(citizen.uuid)).toList();
        if (!board.isEmpty()) parts.add("tasks " + board.subList(Math.max(0, board.size() - MAX_FAILURES), board.size()));
        return String.join("; ", parts);
    }
}
