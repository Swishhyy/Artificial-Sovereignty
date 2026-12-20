package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import java.util.Map;

/**
 * alarm: operation=raise (reason, minutes 1-10, default 2) or clear. A raised alarm is seen by every
 * citizen through check_condition condition=alarm and brings the King's next review forward.
 */
public final class AlarmAction implements WorldAction {
    static final int MAX_CITIZEN_MINUTES = 10;
    private static final int DEFAULT_MINUTES = 2;
    private static final int REVIEW_DELAY_TICKS = 40;

    @Override public Outcome perform(ActionContext context, Map<String, String> args) {
        var record = context.kingdom().housing();
        String operation = args.getOrDefault("operation", "raise");
        if (operation.equals("clear")) {
            record.clearAlarm();
            return Outcome.SUCCESS;
        }
        if (!operation.equals("raise")) throw new IllegalArgumentException("alarm operation must be raise or clear");
        int minutes = GatheringSupport.number(args, "minutes", DEFAULT_MINUTES, 1, MAX_CITIZEN_MINUTES);
        String reason = AlarmField.plain(args.getOrDefault("reason", "alarm"));
        if (reason.length() > AlarmField.MAX_REASON) reason = reason.substring(0, AlarmField.MAX_REASON);
        String who = context.citizen().uuid == null ? "king" : context.citizen().uuid.substring(0, Math.min(8, context.citizen().uuid.length()));
        boolean wasActive = record.alarmActive(context.server().overworld().getGameTime());
        record.raiseAlarm(context.server().overworld().getGameTime(), minutes * AlarmHandler.TICKS_PER_MINUTE, who + ": " + reason);
        if (!wasActive) {
            context.report().accept("Alarm raised by " + who + " at " + context.actor().blockPosition().toShortString() + ": " + reason);
            context.kingdom().nextReviewTick = Math.min(context.kingdom().nextReviewTick, context.server().getTickCount() + REVIEW_DELAY_TICKS);
        }
        return Outcome.SUCCESS;
    }
}
