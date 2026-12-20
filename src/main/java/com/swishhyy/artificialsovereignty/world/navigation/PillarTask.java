package com.swishhyy.artificialsovereignty.world.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.BlockItem;
import java.util.function.Predicate;

/** Pillars straight up the way a player does: jump, and place a carried block under the feet at the top of the jump. */
final class PillarTask extends MotionTask {
    /** Ticks allowed per block before the climb counts as stuck. */
    private static final int TICKS_PER_BLOCK = 40;
    private static final double CENTERING_SPEED = 0.3;

    private final BlockPos base;
    private final int height;
    private final BlockItem item;
    private final Predicate<BlockPos> mayEdit;
    private final NavigationRecord record;
    private int placed;
    private int ticks;

    PillarTask(BlockPos base, int height, BlockItem item, Predicate<BlockPos> mayEdit, NavigationRecord record) {
        this.base = base.immutable();
        this.height = height;
        this.item = item;
        this.mayEdit = mayEdit;
        this.record = record;
    }

    @Override
    void tick(ServerLevel level, Citizen actor) {
        // Teleported, pushed or walked off: this climb no longer belongs to the body.
        if (Math.abs(actor.getBlockX() - base.getX()) > 1 || Math.abs(actor.getBlockZ() - base.getZ()) > 1) {
            done();
            return;
        }
        if (++ticks > TICKS_PER_BLOCK * (height + 1)) {
            fail("pillar stalled after " + placed + " of " + height + " blocks");
            return;
        }
        if (placed >= height) {
            if (actor.onGround()) done();
            return;
        }
        BlockPos next = base.above(placed);
        if (actor.getY() >= next.getY() + 1 && TemporaryBlocks.replaceable(level, next)) {
            String refusal = TemporaryBlocks.place(level, actor, mayEdit, record, item, next);
            if (refusal != null) fail(refusal);
            else placed++;
            return;
        }
        actor.getMoveControl().setWantedPosition(base.getX() + .5, actor.getY(), base.getZ() + .5, CENTERING_SPEED);
        if (!actor.onGround()) return;
        BlockPos head = actor.blockPosition().above(2);
        if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty()) fail("no headroom above " + actor.blockPosition().toShortString());
        else actor.getJumpControl().jump();
    }
}
