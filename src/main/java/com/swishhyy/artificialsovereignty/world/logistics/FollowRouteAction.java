package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/** follow_route: walks a named transport route (optionally reversed) from the stop nearest the actor to its end. */
public final class FollowRouteAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (context.actionTicks() == 1) context.citizen().journey = null;
        String route = args.get("route");
        if (route == null) throw new IllegalArgumentException("follow_route needs route=<name>");
        return Routes.follow(context, route, Boolean.parseBoolean(args.getOrDefault("reverse", "false")));
    }
}
