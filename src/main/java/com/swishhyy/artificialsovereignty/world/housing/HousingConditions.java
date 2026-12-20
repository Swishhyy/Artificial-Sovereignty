package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import java.util.Map;

/** Time-of-day and alarm conditions for check_condition, so templates can schedule sleep and sheltering. */
public final class HousingConditions {
    static final int TICKS_PER_DAY = 24000;

    private HousingConditions() {}

    /** condition=night: the overworld sky is dark (vanilla's sleeping window). */
    public static boolean night(ActionContext context, Map<String, String> args) {
        return context.server().overworld().isDarkOutside();
    }

    /** condition=time_between from,to (0-23999 ticks of the overworld day, 0 = sunrise); wraps past midnight when from > to. */
    public static boolean timeBetween(ActionContext context, Map<String, String> args) {
        int from = GatheringSupport.number(args, "from", 0, 0, TICKS_PER_DAY - 1);
        int to = GatheringSupport.number(args, "to", TICKS_PER_DAY - 1, 0, TICKS_PER_DAY - 1);
        return DayTime.within((int) (context.server().overworld().getOverworldClockTime() % TICKS_PER_DAY), from, to);
    }

    /** condition=alarm: the kingdom's alarm is raised. */
    /** A theft from the kingdom's containers within the last minutes (default 5); seen=true only if a citizen saw the thief. */
    public static boolean theft(ActionContext context, Map<String, String> args) {
        var kingdom = context.kingdom();
        int minutes = args.containsKey("minutes") ? Integer.parseInt(args.get("minutes")) : 5;
        if (kingdom.lastTheftTick == 0 || context.server().overworld().getGameTime() - kingdom.lastTheftTick > minutes * 1200L) return false;
        return !"true".equals(args.get("seen")) || kingdom.lastThief != null;
    }

    public static boolean alarm(ActionContext context, Map<String, String> args) {
        return context.kingdom().housing().alarmActive(context.server().overworld().getGameTime());
    }
}
