package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * fish: with a fishing rod in the main hand, beside open water, waits vanilla's unenchanted bite time
 * (5-30 s) and then rolls one catch from the vanilla fishing loot table; the rod loses one durability.
 * No hook entity is cast, so open-water treasure is never caught (fish and junk only).
 */
public final class FishAction implements WorldAction {
    static final int WATER_SEARCH = 4;
    static final int MIN_WAIT_TICKS = 100;
    static final int MAX_WAIT_TICKS = 600;
    private static final float LOOK_SPEED = 30f;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (!com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction.hold(context, stack -> stack.is(Items.FISHING_ROD))) {
            context.report().accept("fish needs a fishing rod: carry one (craft from 3 sticks and 2 string).");
            return Outcome.FAILURE;
        }
        ItemStack rod = context.actor().getMainHandItem();
        ServerLevel level = context.level();
        BlockPos water = openWater(context);
        if (water == null) {
            context.report().accept("fish needs open water within " + WATER_SEARCH + " blocks of " + context.actor().blockPosition().toShortString() + ".");
            context.citizen().fishingUntil = null;
            return Outcome.FAILURE;
        }
        context.actor().getNavigation().stop();
        context.actor().getLookControl().setLookAt(water.getX() + .5, water.getY() + .5, water.getZ() + .5, LOOK_SPEED, LOOK_SPEED);
        long now = level.getGameTime();
        if (context.citizen().fishingUntil == null || context.actionTicks() == 1) {
            context.citizen().fishingUntil = now + MIN_WAIT_TICKS + level.getRandom().nextInt(MAX_WAIT_TICKS - MIN_WAIT_TICKS + 1);
            return Outcome.RUNNING;
        }
        if (now < context.citizen().fishingUntil) return Outcome.RUNNING;
        context.citizen().fishingUntil = null;
        LootParams params = new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(water))
            .withParameter(LootContextParams.TOOL, rod)
            .withParameter(LootContextParams.THIS_ENTITY, context.actor())
            .create(LootContextParamSets.FISHING);
        var catches = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING).getRandomItems(params);
        GatheringSupport.giveOrDrop(context, catches);
        rod.hurtAndBreak(1, context.actor(), EquipmentSlot.MAINHAND);
        context.actor().playSound(SoundEvents.FISHING_BOBBER_RETRIEVE, 1.0f, 1.0f);
        return Outcome.SUCCESS;
    }

    /** The nearest loaded water source with air above it, within reach of where the actor stands. */
    private static BlockPos openWater(ActionContext context) {
        ServerLevel level = context.level();
        BlockPos center = context.actor().blockPosition();
        BlockPos best = null;
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-WATER_SEARCH, -2, -WATER_SEARCH), center.offset(WATER_SEARCH, 1, WATER_SEARCH))) {
            if (!GatheringSupport.loaded(level, probe) || !level.getFluidState(probe).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)
                || !level.getBlockState(probe.above()).isAir()) continue;
            if (best == null || probe.distSqr(center) < best.distSqr(center)) best = probe.immutable();
        }
        return best;
    }
}
