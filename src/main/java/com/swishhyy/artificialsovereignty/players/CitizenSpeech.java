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
        StringBuilder text = new StringBuilder(citizen.template == null ? "I have no job yet. "
            : "My job: " + readable(citizen.template) + ". ");
        Management management = state.management;
        Task task = management == null ? null : management.heldBy(citizen.uuid);
        if (task != null) text.append("Right now I'm on task ").append(task.id).append(": ").append(task.description).append(". ");
        else if (citizen.currentWork != null) text.append("Right now I'm ").append(doing(citizen.currentWork)).append(". ");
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
            text.append(".");
        }
        return text.toString().strip();
    }

    public static String king(String kingId, KingdomState state, String playerName, String playerUuid) {
        String stance = state.government.playerStance(playerName, playerUuid);
        String office = state.relations().players().appointments.get(playerName);
        return "Speak to me with @" + kingId + " and your message. Our laws: "
            + (state.government.laws.isEmpty() ? "none" : state.government.laws.keySet().stream().map(CitizenSpeech::readable)
                .collect(java.util.stream.Collectors.joining(", ")))
            + ". You are " + state.members.getOrDefault(playerName, "a visitor") + (office == null ? "" : " and our " + readable(office))
            + "; we are " + stance + " toward you.";
    }

    /** A job or law id as words: "shared_stores" becomes "shared stores". */
    static String readable(String id) {
        return id.replace('_', ' ').strip();
    }

    /** What a primitive looks like to a passer-by. */
    static String doing(String action) {
        return switch (action) {
            case "fell_tree" -> "cutting down trees";
            case "mine_block", "mine", "branch_mine", "stair_mine", "tunnel" -> "mining";
            case "harvest" -> "harvesting crops";
            case "plant", "till" -> "working the fields";
            case "move_to", "travel", "follow" -> "on my way somewhere";
            case "explore" -> "exploring";
            case "wait" -> "resting";
            case "sleep" -> "sleeping";
            case "eat" -> "eating";
            case "collect_items" -> "picking up items";
            case "build", "place_block" -> "building";
            case "craft", "furnace" -> "crafting";
            case "store", "fetch", "transfer_items" -> "storing goods";
            case "fish" -> "fishing";
            case "hunt", "attack" -> "hunting";
            case "breed", "feed_animal" -> "tending animals";
            case "shear" -> "shearing sheep";
            case "observe", "find_block" -> "looking around";
            default -> readable(action);
        };
    }

    private static Map.Entry<String, Department> department(Management management, String uuid) {
        if (management == null) return null;
        return management.departments.entrySet().stream()
            .filter(entry -> entry.getValue().members.contains(uuid) || entry.getValue().officers.contains(uuid))
            .findFirst().orElse(null);
    }

    public static String kingdomName(String kingId, KingdomState state) {
        return com.swishhyy.artificialsovereignty.identity.RealmNames.orUnnamed(state.identity, state.government.name);
    }

    private static String clip(String text) {
        return text.length() > MAX_REPORT ? text.substring(0, MAX_REPORT) + "..." : text;
    }
}
