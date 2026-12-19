package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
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
    /** How far a guard may be from its post before it walks back. */
    private static final double POST_TOLERANCE_SQR = 4;
    /** Farther than this the post is not "here"; use travel to get there first. */
    private static final double MAX_POST_DISTANCE = 48;
    private static final double WALK_SPEED = 0.9;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        int watch = bounded(arguments, "watch", DEFAULT_WATCH, MIN_WATCH, MAX_WATCH);
        Villager actor = context.actor();
        CombatState state = CombatState.of(context.citizen());
        if (context.actionTicks() == 1 || state.guardPost == null) state.guardPost = post(context, arguments, state.guardPost);
        BlockPos post = state.guardPost;
        if (!post.closerToCenterThan(actor.position(), MAX_POST_DISTANCE))
            throw new IllegalArgumentException("guard post is more than " + (int) MAX_POST_DISTANCE + " blocks away; travel there first");
        LivingEntity target = Engagement.nearestTarget(context, Vec3.atCenterOf(post), radius, null);
        if (target != null) {
            Engagement.engage(context, target);
            return Outcome.RUNNING;
        }
        if (actor.blockPosition().distSqr(post) <= POST_TOLERANCE_SQR) {
            // The watch only ends back at the post with nobody to fight, so a looped guard never drifts.
            return context.actionTicks() < watch ? Outcome.RUNNING : Outcome.SUCCESS;
        }
        if (actor.getNavigation().isDone() && !actor.getNavigation().moveTo(post.getX() + .5, post.getY(), post.getZ() + .5, WALK_SPEED)) {
            context.report().accept("Guard cannot reach its post at " + post.toShortString());
            return Outcome.FAILURE;
        }
        return Outcome.RUNNING;
    }

    /** x,y,z, else the previous watch's post when standing at it (a looped guard keeps its post), else where it stands. */
    private static BlockPos post(ActionContext context, Map<String, String> arguments, BlockPos previous) {
        if (arguments.containsKey("x") && arguments.containsKey("y") && arguments.containsKey("z"))
            return new BlockPos(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("y")), Integer.parseInt(arguments.get("z")));
        BlockPos here = context.actor().blockPosition();
        return previous != null && here.distSqr(previous) <= POST_TOLERANCE_SQR ? previous : here;
    }

    static int bounded(Map<String, String> arguments, String name, int fallback, int min, int max) {
        int value = arguments.containsKey(name) ? Integer.parseInt(arguments.get(name)) : fallback;
        if (value < min || value > max) throw new IllegalArgumentException(name + " must be " + min + "-" + max);
        return value;
    }
}
