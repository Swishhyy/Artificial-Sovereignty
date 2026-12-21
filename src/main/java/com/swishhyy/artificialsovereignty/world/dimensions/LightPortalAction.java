package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.PortalShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * light_portal: ignites a complete, empty obsidian frame with a carried flint and steel (one durability)
 * or fire charge (consumed), using vanilla's portal shape detection. Nothing is spent on an invalid frame.
 */
public final class LightPortalAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        BlockPos requested = GatheringSupport.position(context, args);
        if (!Portals.withinSight(context, requested, "light_portal")) return Outcome.FAILURE;
        // Vanilla fire opens portals only in the overworld and the nether; administrators may list modded dimensions too.
        if (!DimensionSettings.active().netherPortalDimensions().contains(Portals.dimension(level))) {
            context.report().accept("light_portal: nether portals only light in " + DimensionSettings.active().netherPortalDimensions() + ".");
            return Outcome.FAILURE;
        }
        for (BlockPos candidate : candidates(requested)) {
            if (Portals.isNetherPortal(level, candidate)) {
                Portals.sighted(context, candidate);
                context.report().accept("light_portal: portal at " + candidate.toShortString() + " is already lit.");
                return Outcome.SUCCESS;
            }
        }
        ItemStack igniter = igniter(context.actor().getInventory());
        if (igniter.isEmpty()) {
            context.report().accept("light_portal needs flint_and_steel or fire_charge in inventory.");
            return Outcome.FAILURE;
        }
        BlockPos interior = null;
        PortalShape shape = null;
        for (BlockPos candidate : candidates(requested)) {
            if (!GatheringSupport.loaded(level, candidate) || !level.getBlockState(candidate).isAir()) continue;
            Optional<PortalShape> found = PortalShape.findEmptyPortalShape(level, candidate, Direction.Axis.X);
            if (found.isPresent()) {
                interior = candidate;
                shape = found.get();
                break;
            }
        }
        if (shape == null) {
            context.report().accept("light_portal: no complete empty obsidian frame at or beside " + requested.toShortString() + ".");
            return Outcome.FAILURE;
        }
        Direction.Axis axis = frameAxis(level, interior);
        net.minecraft.world.phys.AABB opening = opening(level, interior, axis);
        // createPortalBlocks fills the whole opening, so every block of it must be editable, not just the interior.
        BlockPos denied = firstDenied(context, opening);
        if (denied != null) {
            context.report().accept("light_portal: may not edit " + denied.toShortString() + " inside the frame.");
            return Outcome.FAILURE;
        }
        Outcome reach = GatheringSupport.approach(context, interior, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        context.actor().getNavigation().stop();
        // Non-player entities pass through a portal at once, so the lighter must not stand in the opening.
        if (context.actor().getBoundingBox().intersects(opening)) {
            // Step out on whichever face of the frame the lighter already leans toward.
            Direction.Axis across = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            double lean = across == Direction.Axis.Z ? context.actor().getZ() - (interior.getZ() + .5)
                : context.actor().getX() - (interior.getX() + .5);
            BlockPos aside = interior.relative(Direction.fromAxisAndDirection(across,
                lean >= 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE), 2);
            return context.actor().getNavigation().moveTo(aside.getX() + .5, aside.getY(), aside.getZ() + .5, 0.6)
                ? Outcome.RUNNING : Outcome.FAILURE;
        }
        context.actor().setPortalCooldown(); // leftover walking momentum must not carry the lighter through
        shape.createPortalBlocks(level);
        if (!Portals.isNetherPortal(level, interior)) {
            context.report().accept("light_portal: the frame at " + interior.toShortString() + " did not open.");
            return Outcome.FAILURE;
        }
        if (igniter.is(Items.FLINT_AND_STEEL)) {
            igniter.hurtAndBreak(1, level, null, broken -> {});
            level.playSound(null, interior, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
        } else {
            igniter.shrink(1);
            level.playSound(null, interior, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
        }
        Portals.sighted(context, interior);
        context.report().accept("Lit nether portal at " + interior.toShortString() + ".");
        return Outcome.SUCCESS;
    }

    private static final int MAX_SPAN = 21;

    /** The frame's horizontal axis: the one whose air run from the interior ends in frame blocks on both sides. */
    private static Direction.Axis frameAxis(ServerLevel level, BlockPos interior) {
        return PortalShape.FRAME.test(level.getBlockState(edge(level, interior, Direction.EAST)))
            && PortalShape.FRAME.test(level.getBlockState(edge(level, interior, Direction.WEST))) ? Direction.Axis.X : Direction.Axis.Z;
    }

    /** The air rectangle inside the frame, which createPortalBlocks fills. */
    private static net.minecraft.world.phys.AABB opening(ServerLevel level, BlockPos interior, Direction.Axis axis) {
        Direction along = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        BlockPos low = edge(level, interior, along.getOpposite()).relative(along);
        BlockPos high = edge(level, interior, along).relative(along.getOpposite());
        int bottom = edge(level, interior, Direction.DOWN).getY() + 1;
        int top = edge(level, interior, Direction.UP).getY() - 1;
        return new net.minecraft.world.phys.AABB(Math.min(low.getX(), high.getX()), bottom, Math.min(low.getZ(), high.getZ()),
            Math.max(low.getX(), high.getX()) + 1, top + 1, Math.max(low.getZ(), high.getZ()) + 1);
    }

    /** First block of the opening (an AABB with exclusive maxima) the kingdom may not edit, or null. */
    private static BlockPos firstDenied(ActionContext context, net.minecraft.world.phys.AABB opening) {
        for (BlockPos pos : BlockPos.betweenClosed((int) opening.minX, (int) opening.minY, (int) opening.minZ,
                (int) opening.maxX - 1, (int) opening.maxY - 1, (int) opening.maxZ - 1))
            if (!context.mayEdit().test(pos)) return pos.immutable();
        return null;
    }

    /** First non-air block from the interior in one direction, at most the largest portal span away. */
    private static BlockPos edge(ServerLevel level, BlockPos from, Direction direction) {
        BlockPos pos = from;
        for (int i = 0; i < MAX_SPAN && level.getBlockState(pos).isAir(); i++) pos = pos.relative(direction);
        return pos;
    }

    /** The given block, then its six neighbours, so a remembered frame block also finds the interior beside it. */
    private static List<BlockPos> candidates(BlockPos requested) {
        List<BlockPos> result = new ArrayList<>();
        result.add(requested);
        result.add(requested.above());
        for (Direction direction : Direction.values()) if (direction != Direction.UP) result.add(requested.relative(direction));
        return result;
    }

    /** Flint and steel first, as it lasts longer, then a fire charge; empty when neither is carried. */
    private static ItemStack igniter(SimpleContainer inventory) {
        ItemStack charge = ItemStack.EMPTY;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.FLINT_AND_STEEL)) return stack;
            if (charge.isEmpty() && stack.is(Items.FIRE_CHARGE)) charge = stack;
        }
        return charge;
    }
}
