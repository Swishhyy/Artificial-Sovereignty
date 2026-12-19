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
import net.minecraft.world.level.Level;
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
        // Vanilla fire only opens portals in these two dimensions.
        if (level.dimension() != Level.OVERWORLD && level.dimension() != Level.NETHER) {
            context.report().accept("light_portal: nether portals only light in the overworld or the nether.");
            return Outcome.FAILURE;
        }
        for (BlockPos candidate : candidates(requested)) {
            if (Portals.isPortal(level, candidate)) {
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
        if (!context.mayEdit().test(interior)) {
            context.report().accept("light_portal: may not edit " + interior.toShortString() + ".");
            return Outcome.FAILURE;
        }
        Outcome reach = GatheringSupport.approach(context, interior, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        shape.createPortalBlocks(level);
        if (!Portals.isPortal(level, interior)) {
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
