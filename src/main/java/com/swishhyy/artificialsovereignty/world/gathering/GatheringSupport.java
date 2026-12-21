package com.swishhyy.artificialsovereignty.world.gathering;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.behavior.StuckWatch;
import com.swishhyy.artificialsovereignty.world.navigation.Pathmaker;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Map;

/** Argument parsing, travel and physical drop handling shared by gathering and farming primitives. */
public final class GatheringSupport {
    /** Blocks within this distance of the actor can be worked on without moving. */
    public static final double REACH = 3;
    private static final double MAX_TRAVEL = 64;
    private static final int MAX_OFFSET = 16;
    private static final double WALK_SPEED = 0.9;

    private GatheringSupport() {}

    public static Identifier id(String value) {
        // RegistryIds uses tryParse: a malformed ID must fail one step, not end the citizen's behavior.
        return com.swishhyy.artificialsovereignty.world.crafting.RegistryIds.id(value);
    }

    public static Item item(String value) {
        Item item = BuiltInRegistries.ITEM.getValue(id(value));
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("Unknown item " + value);
        return item;
    }

    public static int number(Map<String, String> args, String key, int fallback, int min, int max) {
        int result = args.containsKey(key) ? Integer.parseInt(args.get(key)) : fallback;
        if (result < min || result > max) throw new IllegalArgumentException(key + " out of range");
        return result;
    }

    public static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos);
    }

    /** Explicit x,y,z or the remembered block with optional dx/dy/dz offsets, like the core primitives. */
    public static BlockPos position(ActionContext context, Map<String, String> args) {
        if (args.containsKey("x") && args.containsKey("y") && args.containsKey("z")) {
            return new BlockPos(Integer.parseInt(args.get("x")), Integer.parseInt(args.get("y")), Integer.parseInt(args.get("z")));
        }
        if (context.citizen().targetBlock == null) throw new IllegalArgumentException("No remembered target");
        return BlockPos.of(context.citizen().targetBlock).offset(number(args, "dx", 0, -MAX_OFFSET, MAX_OFFSET),
            number(args, "dy", 0, -MAX_OFFSET, MAX_OFFSET), number(args, "dz", 0, -MAX_OFFSET, MAX_OFFSET));
    }

    /** Current in-game day, counted on the overworld clock like the rest of the kingdom's records. */
    public static long day(ServerLevel level) {
        return level.getServer().overworld().getGameTime() / 24000L;
    }

    public static boolean near(ActionContext context, BlockPos pos, double distance) {
        return context.actor().distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= distance * distance;
    }

    /** SUCCESS when within range, RUNNING while walking, FAILURE if unreachable or too far. */
    public static Outcome approach(ActionContext context, BlockPos pos, double range) {
        var citizen = context.citizen();
        double distance = Math.sqrt(context.actor().distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
        if (citizen.walkTarget != pos.asLong()) {
            citizen.walkTarget = pos.asLong();
            citizen.walkClosest = distance;
        } else if (distance < citizen.walkClosest - 1) {
            citizen.walkClosest = distance;
            citizen.progressTick = citizen.actionTicks; // still closing in: not stuck
        }
        if (!loaded(context.level(), pos) || !near(context, pos, MAX_TRAVEL)) {
            context.report().accept("Cannot walk to " + pos.toShortString() + ": it is " + (loaded(context.level(), pos)
                ? "too far away; use travel to get closer first" : "not loaded") + ".");
            return Outcome.FAILURE;
        }
        if (near(context, pos, range)) return Outcome.SUCCESS;
        if (Pathmaker.climbing(context)) return Outcome.RUNNING;
        if (Pathmaker.walk(context.actor(), pos, WALK_SPEED)) return Outcome.RUNNING;
        if (StuckWatch.airborne(context.actor()) || StuckWatch.dropThroughLeaves(context.actor(), context.mayPass())) return Outcome.RUNNING;
        Outcome worked = Pathmaker.step(context, pos);
        if (worked != null) return worked;
        context.report().accept("No walkable path to " + pos.toShortString() + " from " + context.actor().blockPosition().toShortString() + ".");
        return Outcome.FAILURE;
    }

    /** A fall this high does no damage; a worker never breaks the block holding it up over a deeper drop. */
    static final int SAFE_DROP = 3;
    private static final int DROP_SCAN = 32;

    /**
     * How far the actor would fall if the block at pos went: 0 unless pos is right under its feet, else the air
     * (or other block it cannot stand on) below pos, counted up to {@value #DROP_SCAN}.
     */
    static int dropUnder(ActionContext context, BlockPos pos) {
        var box = context.actor().getBoundingBox();
        if (pos.getY() != (int) Math.floor(box.minY - 0.01) || pos.getX() + 1 <= box.minX || pos.getX() >= box.maxX
            || pos.getZ() + 1 <= box.minZ || pos.getZ() >= box.maxZ) return 0;
        ServerLevel level = context.level();
        int drop = 0;
        for (BlockPos below = pos.below(); drop < DROP_SCAN && loaded(level, below)
                && level.getBlockState(below).getCollisionShape(level, below).isEmpty(); below = below.below()) drop++;
        return drop + 1;
    }

    /** Puts real drops into the actor's inventory; anything that does not fit falls at the actor. */
    public static void giveOrDrop(ActionContext context, List<ItemStack> drops) {
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            ItemStack remainder = context.actor().getInventory().addItem(stack);
            if (!remainder.isEmpty()) Block.popResource(context.level(), context.actor().blockPosition(), remainder);
        }
    }

    /** The main-hand item with its remaining durability, e.g. "iron_pickaxe 40% (100/250)", or "nothing". */
    public static String held(LivingEntity entity) {
        ItemStack stack = entity.getMainHandItem();
        if (stack.isEmpty()) return "nothing";
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        String wear = stack.isDamageableItem() ? ToolWear.describe(path, stack.getDamageValue(), stack.getMaxDamage()) : null;
        return wear == null ? path : wear;
    }

    /** Attempts the held tool needs for this block under the survival breaking formula. */
    public static int breakAttempts(ActionContext context, BlockState state, BlockPos pos) {
        SelectToolAction.equipBest(context, state); // a worker reaches for its best tool before swinging, like a player
        return breakAttempts(context.level(), context.actor().getMainHandItem(), state, pos);
    }

    /** Attempts {@code tool} needs for this block under the survival breaking formula, Efficiency included. */
    public static int breakAttempts(ServerLevel level, ItemStack tool, BlockState state, BlockPos pos) {
        boolean harvestable = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        return BreakTiming.attempts(state.getDestroySpeed(level, pos), toolSpeed(level, tool, state), harvestable);
    }

    /**
     * Mining speed of a tool on a block. Efficiency adds level squared plus one, as vanilla's
     * mining_efficiency attribute does, but only when the tool already speeds the block up.
     */
    public static float toolSpeed(ServerLevel level, ItemStack tool, BlockState state) {
        float speed = tool.getDestroySpeed(state);
        if (speed <= 1 || tool.isEmpty()) return speed;
        int efficiency = EnchantmentHelper.getItemEnchantmentLevel(
            level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), tool);
        return efficiency > 0 ? speed + efficiency * efficiency + 1 : speed;
    }

    /**
     * Removes one block without its own drops, gives the actor the block's real loot for the held
     * tool and wears the tool as survival mining does. Block entities are never broken here.
     */
    public static boolean breakAndCollect(ActionContext context, BlockPos pos) {
        ServerLevel level = context.level();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || level.getBlockEntity(pos) != null) return false;
        int drop = dropUnder(context, pos);
        if (drop > SAFE_DROP) {
            context.report().accept("Did not break " + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + " at " + pos.toShortString()
                + ": the worker stands on it over a " + drop + "-block drop.");
            return false;
        }
        ItemStack tool = context.actor().getMainHandItem();
        float hardness = state.getDestroySpeed(level, pos);
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, context.actor(), tool);
        if (!level.destroyBlock(pos, false, context.actor())) return false;
        giveOrDrop(context, drops);
        if (hardness > 0) tool.hurtAndBreak(1, context.actor(), EquipmentSlot.MAINHAND);
        return true;
    }
}
