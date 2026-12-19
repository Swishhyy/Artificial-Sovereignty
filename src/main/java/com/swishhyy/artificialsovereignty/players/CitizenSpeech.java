package com.swishhyy.artificialsovereignty.players;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.management.Task;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Map;

/**
 * What a citizen says when a player speaks to it in person: deterministic facts it knows from its
 * own state and its kingdom's public records. No provider is called; nothing private is revealed
 * (no inventories, plans, memory or other players' records). Officers also report on their department.
 */
public final class CitizenSpeech {
    public static final int MAX_REPORT = 120;

    private CitizenSpeech() {}

    public static String citizen(String kingId, KingdomState state, CitizenState citizen, String playerName, String playerUuid) {
        StringBuilder text = new StringBuilder(citizen.title + " of " + kingdomName(kingId, state) + ": ");
        Management management = state.management;
        Task task = management == null ? null : management.heldBy(citizen.uuid);
        if (task != null) text.append("I am working on task ").append(task.id).append(" (").append(task.description).append("). ");
        else if (citizen.currentAction != null) text.append("I am busy: ").append(citizen.currentAction.replace('_', ' ')).append(". ");
        else text.append(citizen.template == null ? "I await the King's orders. " : "I follow my duties. ");
        Map.Entry<String, Department> department = department(management, citizen.uuid);
        if (department != null) {
            Department unit = department.getValue();
            boolean officer = unit.officers.contains(citizen.uuid);
            text.append(officer ? "I lead the " : "I serve in the ").append(department.getKey()).append(" department");
            if (officer) {
                long open = management.tasks.values().stream().filter(t -> department.getKey().equals(t.department) && !t.status.closed()).count();
                text.append(": ").append(unit.members.size()).append(" members").append(unit.workerQuota == null ? "" : ", quota " + unit.workerQuota)
                    .append(", ").append(open).append(" open tasks")
                    .append(unit.lastReport == null ? "" : ", last report: " + clip(unit.lastReport));
            }
            text.append(". ");
        }
        return text.append(common(kingId, state, playerName, playerUuid)).toString();
    }

    public static String king(String kingId, KingdomState state, String playerName, String playerUuid) {
        return "King " + kingId + " of " + kingdomName(kingId, state) + " (sovereign #" + state.generation + "): speak to me with \"@"
            + kingId + " <words>\"; petitions with \"@" + kingId + " propose|apply|petition ...\". " + common(kingId, state, playerName, playerUuid);
    }

    private static String common(String kingId, KingdomState state, String playerName, String playerUuid) {
        String stance = state.government.playerStance(playerName, playerUuid);
        String office = state.relations().players().appointments.get(playerName);
        return "Our laws: " + (state.government.laws.isEmpty() ? "none" : String.join(", ", state.government.laws.keySet()))
            + ". You are " + state.members.getOrDefault(playerName, "a visitor") + (office == null ? "" : " and our " + office)
            + "; we are " + stance + " toward you. See /kingdom screen " + kingId + ".";
    }

    private static Map.Entry<String, Department> department(Management management, String uuid) {
        if (management == null) return null;
        return management.departments.entrySet().stream()
            .filter(entry -> entry.getValue().members.contains(uuid) || entry.getValue().officers.contains(uuid))
            .findFirst().orElse(null);
    }

    private static String kingdomName(String kingId, KingdomState state) {
        if (state.identity != null && state.identity.name != null) return state.identity.name;
        return state.government.name.isBlank() ? kingId : state.government.name;
    }

    private static String clip(String text) {
        return text.length() > MAX_REPORT ? text.substring(0, MAX_REPORT) + "..." : text;
    }
}
