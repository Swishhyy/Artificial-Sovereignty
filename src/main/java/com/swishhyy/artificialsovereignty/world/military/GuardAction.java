package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * "guard": stand one watch at a post, engaging permitted hostiles that come within radius of it and
 * returning to the post afterwards. Succeeds when the watch ends; loop the state to keep guarding.
 */
public final class GuardAction implements WorldAction {
    static final int MIN_RADIUS = 4;
    static final int MAX_RADIUS = 24;
    private static final int DEFAULT_RADIUS = 12;
    /** Watch length in attempts (about one per second); stays under the runtime's per-state attempt cap. */
    static final int MIN_WATCH = 10;
    static final int MAX_WATCH = 120;
    private static final int DEFAULT_WATCH = 60;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        int watch = bounded(arguments, "watch", DEFAULT_WATCH, MIN_WATCH, MAX_WATCH);
        CombatState state = CombatState.of(context.citizen());
        if (context.actionTicks() == 1 || state.guardPost == null) state.guardPost = post(context, arguments, state.guardPost);
        BlockPos post = state.guardPost;
        Station.requireNear(context, post, "guard post");
        return Station.hold(context, post, Vec3.atCenterOf(post), radius, watch, "Guard");
    }

    /** x,y,z, else the previous watch's post when standing at it (a looped guard keeps its post), else where it stands. */
    private static BlockPos post(ActionContext context, Map<String, String> arguments, BlockPos previous) {
        if (arguments.containsKey("x") && arguments.containsKey("y") && arguments.containsKey("z"))
            return new BlockPos(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("y")), Integer.parseInt(arguments.get("z")));
        BlockPos here = context.actor().blockPosition();
        return previous != null && here.distSqr(previous) <= Station.TOLERANCE_SQR ? previous : here;
    }

    static int bounded(Map<String, String> arguments, String name, int fallback, int min, int max) {
        int value = arguments.containsKey(name) ? Integer.parseInt(arguments.get(name)) : fallback;
        if (value < min || value > max) throw new IllegalArgumentException(name + " must be " + min + "-" + max);
        return value;
    }
}
