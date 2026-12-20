package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * throw_eye: throws one carried eye of ender exactly as a player's throw does. Vanilla's own search picks where the
 * eye flies; the kingdom learns only the visible flight direction (or that it sank close by). The real eye entity
 * then shatters or drops as an item, which collect_items can pick up.
 */
public final class ThrowEyeAction implements WorldAction {
    /** Chunk radius of vanilla's eye-of-ender structure search. */
    private static final int SEARCH_CHUNKS = 100;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        Citizen actor = context.actor();
        EyeBearings bearings = context.kingdom().eyeBearings();
        if (bearings.coolingDown(level.getGameTime())) {
            context.report().accept("throw_eye: the kingdom threw an eye less than " + EyeBearings.THROW_COOLDOWN_TICKS / 20 + " seconds ago.");
            return Outcome.FAILURE;
        }
        ItemStack eye = Portals.carried(actor, Items.ENDER_EYE);
        if (eye.isEmpty()) {
            context.report().accept("throw_eye needs an ender_eye in inventory.");
            return Outcome.FAILURE;
        }
        BlockPos target = level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, actor.blockPosition(), SEARCH_CHUNKS, false);
        if (target == null) {
            // A player's eye does not leave the hand here either, so nothing is spent.
            context.report().accept("throw_eye: the eye will not fly in " + Portals.dimension(level) + " here.");
            bearings.lastThrowTick = level.getGameTime();
            return Outcome.FAILURE;
        }
        EyeOfEnder thrown = new EyeOfEnder(level, actor.getX(), actor.getY(0.5), actor.getZ());
        thrown.setItem(eye.copyWithCount(1));
        thrown.signalTo(Vec3.atLowerCornerOf(target));
        level.addFreshEntity(thrown);
        level.playSound(null, actor.getX(), actor.getY(), actor.getZ(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL,
            0.5f, 0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));
        eye.shrink(1);
        var bearing = bearings.record(Portals.dimension(level), actor.getBlockX(), actor.getBlockZ(),
            target.getX() - actor.getX(), target.getZ() - actor.getZ(), Portals.day(level), level.getGameTime());
        context.report().accept("Threw an eye of ender at " + actor.blockPosition().toShortString() + ": it " + EyeBearings.describe(bearing) + ".");
        return Outcome.SUCCESS;
    }
}
