package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/**
 * manage_department: one officer operation inside the officer's own department, limited by its permissions.
 * operation=round (default) staffs, hands out tasks, releases and reports; distribute applies role templates;
 * request_assistance asks the King (and optionally another department); respond_emergency / stand_down
 * switch the department to and from its emergency template.
 */
public final class ManageDepartmentAction implements WorldAction {
    /** Ticks after which an assistance request brings the King's review forward. */
    private static final long ASSISTANCE_REVIEW_DELAY = 40;
    private static final int MAX_REQUEST_NOTE = 120;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        KingdomState kingdom = context.kingdom();
        Management board = kingdom.management();
        String officer = context.actor().getUUID().toString();
        long day = Roster.day(context.server());
        String operation = arguments.getOrDefault("operation", "round");
        switch (operation) {
            case "round" -> {
                var round = board.manage(officer, new Management.RoundInput(Roster.activity(kingdom), Roster.problems(context.server(), kingdom),
                    Roster.inventory(context.actor().getInventory()), Roster.stored(kingdom), context.level().getOverworldClockTime()),
                    kingdom.templates::containsKey, day);
                apply(kingdom, round.assign());
                context.report().accept("department " + round.department() + " assigned " + round.assign().size()
                    + (round.handed().isEmpty() ? "" : ", handed tasks " + round.handed())
                    + (round.released().isEmpty() ? "" : ", released " + round.released())
                    + (round.report() == null ? "" : "; " + round.report()));
            }
            case "distribute" -> {
                var assign = board.distribute(officer, Roster.activity(kingdom), kingdom.templates::containsKey);
                apply(kingdom, assign);
                context.report().accept("distributed role templates to " + assign.size() + " members");
            }
            case "request_assistance" -> {
                String note = arguments.getOrDefault("note", "assistance needed").strip();
                note = note.substring(0, Math.min(MAX_REQUEST_NOTE, note.length()));
                String from = board.requestAssistance(officer, arguments.get("department"), note, context.server().getTickCount(), day);
                if (kingdom.inbox.size() < Roster.INBOX_LIMIT) kingdom.inbox.add("department " + from + " requests assistance: " + note);
                kingdom.nextReviewTick = Math.min(kingdom.nextReviewTick, context.server().getTickCount() + ASSISTANCE_REVIEW_DELAY);
            }
            case "respond_emergency", "stand_down" -> {
                String name = board.declareEmergency(officer, operation.equals("respond_emergency"));
                EmergencyCoordinator.apply(kingdom);
                context.report().accept("department " + name + (operation.equals("stand_down") ? " stood down" : " responds to an emergency"));
            }
            default -> throw new IllegalArgumentException("manage_department operation must be round, distribute, request_assistance,"
                + " respond_emergency or stand_down, got '" + operation + "'; e.g. {\"operation\":\"distribute\"}");
        }
        return Outcome.SUCCESS;
    }

    private static void apply(KingdomState kingdom, Map<String, String> assign) {
        for (CitizenState worker : kingdom.workers) {
            String template = assign.get(worker.uuid);
            if (template != null) worker.assign(template);
        }
    }
}
