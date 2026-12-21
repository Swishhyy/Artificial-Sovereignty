package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.construction.Orientation;
import com.swishhyy.artificialsovereignty.economy.CraftPlan;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.economy.SurvivalRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import java.util.ArrayList;
import java.util.HashMap;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Bounded, local, synchronous primitives. No model or command execution. */
final class WorldActions {
    /** Paced attempts above this cannot finish within the game's per-action attempt limit. */
    private static final int MAX_MINE_ATTEMPTS = 120;
    private final ServerLevel level;
    private final Citizen actor;
    private final CitizenState citizen;
    private final Citizen king;
    private final Predicate<BlockPos> mayEdit;
    /** Where loose items may be picked up: wider than mayEdit (no claim needed), never protected or foreign land. */
    private final Predicate<BlockPos> mayGather;
    private final Predicate<LivingEntity> mayAttack;
    private final Consumer<String> report;
    private final Map<String, Blueprint> blueprints;
    /** The kingdom's crafting memory: a grid that worked before lets craft item=NAME run without one. */
    com.swishhyy.artificialsovereignty.knowledge.RecipeBook recipes;
    /** Set by a successful chest transfer_items, so the caller can ledger registered storage. */
    /** This step's context, for the shared way-making fallback when no path leads to a target. */
    com.swishhyy.artificialsovereignty.world.action.ActionContext context;
    BlockPos chestMoved;
    int chestDelta;

    WorldActions(Citizen actor, CitizenState citizen, Citizen king,
                 Predicate<BlockPos> mayEdit, Predicate<BlockPos> mayGather, Predicate<LivingEntity> mayAttack,
                 Consumer<String> report, Map<String, Blueprint> blueprints) {
        this.level = (ServerLevel) actor.level();
        this.actor = actor;
        this.citizen = citizen;
        this.king = king;
        this.mayEdit = mayEdit;
        this.mayGather = mayGather;
        this.mayAttack = mayAttack;
        this.report = report;
        this.blueprints = blueprints;
    }

    /** Throws IllegalArgumentException with the reason for bad arguments; the interpreter records it as a failure. */
    Outcome perform(String action, Map<String, String> args) {
        return switch (action) {
                case "find_block" -> find(args);
                case "move_to" -> move(args);
                case "observe" -> observe();
                case "harvest" -> harvest(args);
                case "mine_block" -> mine(args);
                case "place_block" -> place(args);
                case "collect_items" -> collect(args);
                case "furnace" -> furnace(args);
                case "craft" -> craft(args);
                case "transfer_items" -> transfer(args);
                case "equip" -> equip(args);
                case "unequip" -> unequip();
                case "build" -> build(args);
                case "sleep" -> sleep();
                case "interact" -> interact(args);
                case "check_condition" -> check(args);
                default -> throw new IllegalArgumentException("no core implementation of primitive " + action);
        };
    }

    private static Identifier id(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("missing item or block ID argument, e.g. \"item\":\"oak_log\"");
        return com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport.id(value);
    }

    static Item item(String value) {
        Item item = BuiltInRegistries.ITEM.getValue(id(value));
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("unknown item '" + value + "'; use an item ID like oak_planks");
        return item;
    }

    private static Block block(String value) {
        Block block = BuiltInRegistries.BLOCK.getValue(id(value));
        if (block == null || block == Blocks.AIR) throw new IllegalArgumentException("unknown block '" + value + "'; use a block ID like oak_log");
        return block;
    }

    private int number(Map<String, String> args, String key, int fallback, int min, int max) {
        int result = args.containsKey(key) ? Integer.parseInt(args.get(key)) : fallback;
        if (result < min || result > max) throw new IllegalArgumentException(key + " must be " + min + "-" + max + ", got " + result);
        return result;
    }

    private boolean loaded(BlockPos pos) {
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos);
    }

    private BlockPos position(Map<String, String> args) {
        if (args.containsKey("x") && args.containsKey("y") && args.containsKey("z")) {
            return new BlockPos(Integer.parseInt(args.get("x")), Integer.parseInt(args.get("y")), Integer.parseInt(args.get("z")));
        }
        if (citizen.targetBlock == null) throw new IllegalArgumentException("no remembered target; run find_block first or pass x,y,z");
        return BlockPos.of(citizen.targetBlock).offset(number(args, "dx", 0, -16, 16),
            number(args, "dy", 0, -16, 16), number(args, "dz", 0, -16, 16));
    }

    private boolean near(BlockPos pos, double distance) {
        return actor.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= distance * distance;
    }

    /** Longest single walk; farther targets are approached in hops of {@value #HOP} blocks over loaded ground. */
    private static final int MAX_WALK = 64;
    private static final int HOP = 40;
    private static final int SHORT_HOP = 16;

    /** Starts walking to the surface {@code distance} blocks toward the target; false when no path leads there. */
    private boolean stretchToward(BlockPos pos, int distance) {
        double dx = pos.getX() - actor.getX(), dz = pos.getZ() - actor.getZ(), length = Math.hypot(dx, dz);
        if (length < 1) return false;
        double step = Math.min(distance, length);
        int x = (int) Math.floor(actor.getX() + dx / length * step), z = (int) Math.floor(actor.getZ() + dz / length * step);
        BlockPos hop = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        return loaded(hop) && actor.getNavigation().moveTo(hop.getX() + .5, hop.getY(), hop.getZ() + .5, 0.9);
    }

    private Outcome navigate(BlockPos pos, double range) {
        double distance = Math.sqrt(actor.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
        boolean sameWalk = citizen.walkTarget == pos.asLong();
        if (citizen.walkTarget != pos.asLong()) {
            citizen.walkTarget = pos.asLong();
            citizen.walkClosest = distance;
        } else if (distance < citizen.walkClosest - 1) {
            citizen.walkClosest = distance;
            citizen.progressTick = citizen.actionTicks; // still closing in: not stuck
        }
        if (!loaded(pos)) {
            report.accept("Cannot walk to " + pos.toShortString() + ": it is not loaded.");
            return Outcome.FAILURE;
        }
        if (!near(pos, MAX_WALK)) {
            // Like a player walking home from afar: head toward it one stretch at a time.
            if (stretchToward(pos, HOP)) return Outcome.RUNNING;
            report.accept("Cannot walk to " + pos.toShortString() + ": it is " + (int) distance
                + " blocks away and no path leads that way; use travel.");
            return Outcome.FAILURE;
        }
        if (near(pos, range)) return Outcome.SUCCESS;
        if (context != null && com.swishhyy.artificialsovereignty.world.navigation.Pathmaker.climbing(context)) return Outcome.RUNNING;
        if (sameWalk && actor.getNavigation().isInProgress()) return Outcome.RUNNING; // keep walking the path (or stretch) already found
        if (com.swishhyy.artificialsovereignty.world.navigation.Pathmaker.walk(actor, pos, 0.9)) return Outcome.RUNNING;
        // Path searches reach about 48 blocks; a farther or winding target is approached in shorter stretches.
        if (!near(pos, SHORT_HOP) && (stretchToward(pos, HOP) || stretchToward(pos, SHORT_HOP))) return Outcome.RUNNING;
        if (com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.airborne(actor)
                || com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.dropThroughLeaves(actor, mayEdit)) return Outcome.RUNNING;
        Outcome worked = context == null ? null : com.swishhyy.artificialsovereignty.world.navigation.Pathmaker.step(context, pos);
        if (worked != null) return worked;
        report.accept("No walkable path to " + pos.toShortString() + " from " + actor.blockPosition().toShortString() + ".");
        return Outcome.FAILURE;
    }

    private Outcome find(Map<String, String> args) {
        String wanted = args.get("block");
        // "#logs" style names any block of a tag, so a King asking for wood is not stuck on one kind of tree.
        java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> matches;
        if (wanted != null && wanted.startsWith("#")) {
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, id(wanted.substring(1)));
            matches = state -> state.is(tag);
        } else {
            Block target = block(wanted);
            matches = state -> state.is(target);
        }
        int radius = number(args, "radius", 8, 1, 16);
        BlockPos center = actor.blockPosition();
        BlockPos closest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-radius, -4, -radius), center.offset(radius, 4, radius))) {
            if (!loaded(probe) || !matches.test(level.getBlockState(probe))) continue;
            if ("true".equals(args.get("mature")) && !com.swishhyy.artificialsovereignty.world.farming.Ripeness.mature(level, probe)) continue;
            double distance = actor.distanceToSqr(probe.getX(), probe.getY(), probe.getZ());
            if (distance < best) {
                best = distance;
                closest = probe.immutable();
            }
        }
        citizen.targetBlock = closest == null ? null : closest.asLong();
        if (closest == null) report.accept("find_block found no " + wanted + ("true".equals(args.get("mature")) ? " ready to harvest" : "")
            + " within " + radius + " blocks of " + center.toShortString() + (wanted != null && wanted.endsWith("_log")
                ? "; block=#logs finds any kind of log, and travel nearest=forest walks to remembered woods" : "") + ".");
        return closest == null ? Outcome.FAILURE : Outcome.SUCCESS;
    }

    private Outcome move(Map<String, String> args) {
        String target = args.getOrDefault("target", "block");
        if (target.equals("king")) {
            if (king == null || king.level() != level) return Outcome.FAILURE;
            return navigate(king.blockPosition(), 3);
        }
        if (target.startsWith("hostile:")) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayerByName(target.substring(8));
            if (player == null || player.level() != level || !player.isAlive() || !mayAttack.test(player)
                || actor.distanceToSqr(player) > 4096) return Outcome.FAILURE;
            if (actor.distanceToSqr(player) <= 6.25 && actor.hasLineOfSight(player)) return Outcome.SUCCESS;
            return actor.getNavigation().moveTo(player.getX(), player.getY(), player.getZ(), 1.0)
                ? Outcome.RUNNING : Outcome.FAILURE;
        }
        if (target.equals("nearest_player")) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayers().stream()
                .filter(player -> player.level() == level && actor.distanceToSqr(player) <= 4096)
                .min(java.util.Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
            return p == null ? Outcome.FAILURE : navigate(p.blockPosition(), 3);
        }
        if ("bed".equals(target) && citizen.bed != null) {
            // The bed position means nothing in another dimension; walking to the same coordinates there is wrong.
            if (citizen.bedDimension != null && !level.dimension().identifier().toString().equals(citizen.bedDimension)) return Outcome.FAILURE;
            return navigate(BlockPos.of(Long.parseLong(citizen.bed)), 2);
        }
        return navigate(position(args), 2.5);
    }

    private Outcome observe() {
        report.accept(scan(actor));
        return Outcome.SUCCESS;
    }

    static String scan(Citizen actor) {
        ServerLevel level = (ServerLevel) actor.level();
        Map<String, Integer> blocks = new TreeMap<>();
        BlockPos origin = actor.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-6,-2,-6), origin.offset(6,3,6))) {
            if (!level.hasChunkAt(p) || level.isOutsideBuildHeight(p)) continue;
            var state = level.getBlockState(p);
            if (!state.isAir()) blocks.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 1, Integer::sum);
        }
        return "At " + origin + ", observed " + blocks + "; inventory " + describe(actor.getInventory())
            + "; holding " + com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport.held(actor);
    }

    static String describe(Container inventory) {
        Map<String, Integer> counts = new TreeMap<>();
        StringBuilder worn = new StringBuilder();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (!s.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
            if (s.isDamaged()) worn.append(", ").append(com.swishhyy.artificialsovereignty.world.gathering.ToolWear.describe(
                BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getDamageValue(), s.getMaxDamage()));
        }
        return worn.isEmpty() ? counts.toString() : counts + " worn: " + worn.substring(2);
    }

    private Outcome harvest(Map<String, String> args) {
        BlockPos pos = position(args);
        if (!loaded(pos) || !mayEdit.test(pos)) {
            report.accept("harvest: " + pos.toShortString() + " is not loaded or outside the land you may change.");
            return Outcome.FAILURE;
        }
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) {
            report.accept("harvest: " + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + " at " + pos.toShortString()
                + (state.getBlock() instanceof CropBlock ? " is not ripe yet" : " is not a crop") + "; find_block with mature=true finds a ripe one.");
            return Outcome.FAILURE;
        }
        Outcome approach = navigate(pos, 3);
        if (approach != Outcome.SUCCESS) return approach;
        var drops = Block.getDrops(state, level, pos, null, actor, actor.getMainHandItem());
        Item seed = switch (BuiltInRegistries.BLOCK.getKey(crop).toString()) {
            case "minecraft:wheat" -> Items.WHEAT_SEEDS;
            case "minecraft:carrots" -> Items.CARROT;
            case "minecraft:potatoes" -> Items.POTATO;
            case "minecraft:beetroots" -> Items.BEETROOT_SEEDS;
            default -> null;
        };
        if (seed == null) {
            report.accept("harvest: " + BuiltInRegistries.BLOCK.getKey(crop) + " is not a replantable field crop; fell_tree, mine_block or another action gathers it.");
            return Outcome.FAILURE;
        }
        var replant = drops.stream().filter(s -> s.is(seed) && !s.isEmpty()).findFirst();
        if (replant.isEmpty() || !level.setBlock(pos, crop.defaultBlockState(), 3)) {
            report.accept("harvest: the crop at " + pos.toShortString() + " gave no seed to replant.");
            return Outcome.FAILURE;
        }
        replant.get().shrink(1);
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            ItemStack remainder = actor.getInventory().addItem(stack);
            if (!remainder.isEmpty()) Block.popResource(level, pos, remainder);
        }
        return Outcome.SUCCESS;
    }

    private Outcome mine(Map<String, String> args) {
        BlockPos pos = position(args);
        if (!loaded(pos) || !mayEdit.test(pos)) {
            report.accept("mine_block: " + pos.toShortString() + " is not loaded or outside the land you may change.");
            return Outcome.FAILURE;
        }
        var state = level.getBlockState(pos);
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || level.getBlockEntity(pos) != null) {
            report.accept("mine_block: " + name + " at " + pos.toShortString() + (state.isAir() ? " is already gone." : " cannot be mined this way."));
            return Outcome.FAILURE;
        }
        if (args.containsKey("block") && !state.is(block(args.get("block")))) {
            report.accept("mine_block: " + pos.toShortString() + " holds " + name + ", not " + args.get("block") + ".");
            return Outcome.FAILURE;
        }
        holdBestFor(state);
        if (state.requiresCorrectToolForDrops() && !actor.getMainHandItem().isCorrectToolForDrops(state)) {
            report.accept("mine_block: " + name + " drops nothing without the right tool, and none is carried; ask knowledge about " + name + ".");
            return Outcome.FAILURE;
        }
        Outcome approach = navigate(pos, 3);
        if (approach != Outcome.SUCCESS) return approach;
        if (pos.equals(actor.blockPosition().below()) && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                && level.getBlockState(pos.below(2)).getCollisionShape(level, pos.below(2)).isEmpty()
                && level.getBlockState(pos.below(3)).getCollisionShape(level, pos.below(3)).isEmpty()) {
            report.accept("mine_block refused: the worker stands on " + pos.toShortString() + " over a drop.");
            return Outcome.FAILURE;
        }
        String hazard = com.swishhyy.artificialsovereignty.world.mining.MiningHazards.singleBlock(level, pos, actor.blockPosition());
        if (hazard != null) {
            report.accept("mine_block refused: " + hazard + ".");
            return Outcome.FAILURE;
        }
        // Mining is paced by the survival breaking time for the held tool, never an instantaneous bulk edit.
        int needed = com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport.breakAttempts(level, actor.getMainHandItem(), state, pos);
        if (needed > MAX_MINE_ATTEMPTS) {
            report.accept("Mining " + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + " is too slow with the held tool.");
            return Outcome.FAILURE;
        }
        if (citizen.breakingBlock == null || citizen.breakingBlock != pos.asLong()) {
            citizen.breakingBlock = pos.asLong();
            citizen.breakingAttempts = 0;
        }
        if (++citizen.breakingAttempts < needed) return Outcome.RUNNING;
        citizen.breakingBlock = null;
        boolean removed = level.destroyBlock(pos, false, actor);
        if (removed) {
            Block.dropResources(state, level, pos, null, actor, actor.getMainHandItem());
            actor.getMainHandItem().hurtAndBreak(1, actor, EquipmentSlot.MAINHAND);
        }
        return removed ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private Outcome place(Map<String, String> args) {
        Item item = item(args.get("item"));
        if (!(item instanceof BlockItem blockItem)) {
            report.accept("place: " + args.get("item") + " is not a placeable block.");
            return Outcome.FAILURE;
        }
        if (PhysicalInventory.count(actor.getInventory(), item) < 1) {
            report.accept("place: carries no " + BuiltInRegistries.ITEM.getKey(item) + "; craft it or take it from storage first.");
            return Outcome.FAILURE;
        }
        BlockPos pos = position(args);
        if (!loaded(pos) || !mayEdit.test(pos) || !level.getBlockState(pos).isAir()) {
            report.accept("place: cannot place at " + pos.toShortString() + ": " + (!loaded(pos) ? "that area is not loaded."
                : !mayEdit.test(pos) ? "the kingdom may not edit there (outside its founded claim, or protected)."
                : "it is already " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()) + "."));
            return Outcome.FAILURE;
        }
        if (actor.blockPosition().equals(pos) || actor.blockPosition().above().equals(pos)
            || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty()) {
            report.accept("place: someone is standing at " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        Block block = blockItem.getBlock();
        var state = block.defaultBlockState();
        Direction direction = switch (args.getOrDefault("facing", "north")) {
            case "south" -> Direction.SOUTH;
            case "west" -> Direction.WEST;
            case "east" -> Direction.EAST;
            default -> Direction.NORTH;
        };
        String footing = com.swishhyy.artificialsovereignty.world.housing.Footing.problem(level, pos, state,
            block instanceof BedBlock ? pos.relative(direction) : null);
        if (footing != null) {
            report.accept("place: " + BuiltInRegistries.ITEM.getKey(item) + " should not go at " + pos.toShortString() + ": "
                + footing + ". Use stone, dirt or planks.");
            return Outcome.FAILURE;
        }
        Outcome approach = navigate(pos, 3);
        if (approach != Outcome.SUCCESS) return approach;
        if (block instanceof DoorBlock) {
            BlockPos top = pos.above();
            if (!loaded(top) || !mayEdit.test(top) || !level.getBlockState(top).isAir()
                || !level.getEntitiesOfClass(LivingEntity.class, new AABB(top), LivingEntity::isAlive).isEmpty()
                || !state.canSurvive(level, pos)) return Outcome.FAILURE;
            var lower = state.setValue(DoorBlock.FACING, direction).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
            if (!level.setBlock(pos, lower, 2)) return Outcome.FAILURE;
            if (!level.setBlock(top, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                return Outcome.FAILURE;
            }
        } else if (block instanceof BedBlock) {
            BlockPos head = pos.relative(direction);
            if (!loaded(head) || !mayEdit.test(head) || !level.getBlockState(head).isAir()
                || !level.getEntitiesOfClass(LivingEntity.class, new AABB(head), LivingEntity::isAlive).isEmpty()
                || !level.getBlockState(pos.below()).isSolid() || !level.getBlockState(head.below()).isSolid()) return Outcome.FAILURE;
            var footState = state.setValue(BedBlock.FACING, direction).setValue(BedBlock.PART, BedPart.FOOT);
            var headState = footState.setValue(BedBlock.PART, BedPart.HEAD);
            if (!level.setBlock(pos, footState, 2)) return Outcome.FAILURE;
            if (!level.setBlock(head, headState, 3)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                return Outcome.FAILURE;
            }
        } else {
            if (args.containsKey("facing")) state = state.trySetValue(BlockStateProperties.HORIZONTAL_FACING, direction);
            if (!state.canSurvive(level, pos) || !level.setBlock(pos, state, 3)) return Outcome.FAILURE;
        }
        PhysicalInventory.take(actor.getInventory(), item, 1);
        return Outcome.SUCCESS;
    }

    private Outcome collect(Map<String, String> args) {
        Item filter = args.containsKey("item") ? item(args.get("item")) : null;
        var nearby = level.getEntitiesOfClass(ItemEntity.class, actor.getBoundingBox().inflate(8),
            // Like any other world edit: only where the kingdom may work (never protected areas or other claims).
            e -> e.isAlive() && mayGather.test(e.blockPosition()) && (filter == null || e.getItem().is(filter)));
        // Items under their pickup delay (fresh drops, a player's death drops) are waited for, never taken early.
        ItemEntity closest = nearby.stream().filter(e -> !e.hasPickUpDelay())
            .min(java.util.Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (closest == null) {
            if (!nearby.isEmpty()) return Outcome.RUNNING;
            report.accept("collect_items: no dropped " + (filter == null ? "items" : BuiltInRegistries.ITEM.getKey(filter).getPath())
                + " within 8 blocks to pick up.");
            return Outcome.FAILURE;
        }
        if (actor.distanceToSqr(closest) > 4) return navigate(closest.blockPosition(), 1.5);
        var stack = closest.getItem();
        // Never strip item components from special stacks: only ordinary default stacks are handled.
        if (!ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()))) {
            report.accept("collect_items: leaves the named or enchanted item alone.");
            return Outcome.FAILURE;
        }
        int take = Math.min(stack.getCount(), PhysicalInventory.capacity(actor.getInventory(), stack.getItem()));
        if (take <= 0 || !PhysicalInventory.put(actor.getInventory(), stack.getItem(), take)) {
            report.accept("collect_items: pockets are full; store or drop something first.");
            return Outcome.FAILURE;
        }
        stack.shrink(take);
        if (stack.isEmpty()) closest.discard();
        return Outcome.SUCCESS;
    }

    private Outcome craft(Map<String, String> args) {
        if (args.containsKey("grid")) return craftGrid(args);
        String name = id(args.get("item")).getPath();
        var recipe = SurvivalRecipes.RECIPES.get(name);
        if (recipe == null) {
            String[] remembered = recipes == null ? null : recipes.grid(name);
            if (remembered != null) {
                Map<String, String> fromMemory = new HashMap<>(args);
                fromMemory.put("grid", remembered[0]);
                fromMemory.put("size", remembered[1]);
                fromMemory.put("item", name);
                return craftGrid(fromMemory);
            }
            report.accept("craft: no simple recipe for " + name + " and none remembered; use grid=... with the real crafting pattern"
                + " once (it is then remembered), or ask knowledge about " + name + ".");
            return Outcome.FAILURE;
        }
        CraftPlan.Result plan = CraftPlan.of(name, carriedCounts());
        if (!plan.missing().isEmpty()) return gatherFor(args, name, plan.missing());
        if (recipe.table()) {
            Outcome table = atCraftingTable(args);
            if (table != Outcome.SUCCESS) return table;
        }
        return carryOut(plan) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private boolean carryOut(CraftPlan.Result plan) {
        var stock = new com.swishhyy.artificialsovereignty.economy.ContainerStock(actor.getInventory());
        for (CraftPlan.Step step : plan.steps()) {
            Map<Item, Integer> inputs = new HashMap<>();
            step.inputs().forEach((id, count) -> inputs.put(item(id), count));
            if (!com.swishhyy.artificialsovereignty.economy.ItemExchange.exchange(stock, inputs, item(step.output()), step.count())) {
                report.accept("craft: no room to carry " + step.output() + "; store something first.");
                return false;
            }
        }
        return true;
    }

    private Map<String, Integer> carriedCounts() {
        Map<String, Integer> counts = new TreeMap<>();
        Container inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            Item item = inventory.getItem(slot).getItem();
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            int count = PhysicalInventory.count(inventory, item);
            if (count > 0 && id.getNamespace().equals("minecraft")) counts.put(id.getPath(), count);
        }
        return counts;
    }

    /** Fetches the first missing material from storage=NAME, or fails naming everything missing. */
    private Outcome gatherFor(Map<String, String> args, String name, Map<String, Integer> missing) {
        String storage = args.get("storage");
        if (storage != null && context != null) {
            var need = missing.entrySet().iterator().next();
            Map<String, Integer> sources = new java.util.LinkedHashMap<>();
            if (need.getKey().equals(CraftPlan.PLANKS)) {
                for (String wood : CraftPlan.WOODS) sources.put(wood + "_planks", need.getValue());
                for (String wood : CraftPlan.WOODS) sources.put(wood + "_log", (need.getValue() + CraftPlan.PLANKS_PER_LOG - 1) / CraftPlan.PLANKS_PER_LOG);
            } else sources.put(need.getKey(), need.getValue());
            for (var source : sources.entrySet())
                if (com.swishhyy.artificialsovereignty.world.logistics.FetchAction.known(context, storage, item(source.getKey())) > 0) {
                    Outcome fetched = com.swishhyy.artificialsovereignty.world.logistics.FetchAction.fetch(context, storage, item(source.getKey()), source.getValue());
                    return fetched == Outcome.SUCCESS ? Outcome.RUNNING : fetched;
                }
        }
        report.accept("craft: " + name + " still needs " + String.join(", ", missing.entrySet().stream().map(need -> need.getValue() + " "
            + (need.getKey().equals(CraftPlan.PLANKS) ? "planks of any wood (1 log makes 4)" : need.getKey())).toList())
            + (storage == null ? "; carry them, or add storage=<name> to fetch them." : "; storage " + storage + " has none of it."));
        return Outcome.FAILURE;
    }

    /**
     * Advanced crafting uses Minecraft's live recipe manager (including data packs).
     * The King supplies a 2x2 or 3x3 row-major grid; real stacks (damaged, enchanted, potions) are used and remainders returned.
     */
    private Outcome craftGrid(Map<String, String> args) {
        int size = number(args, "size", 3, 2, 3);
        if (size == 3) {
            Outcome table = atCraftingTable(args);
            if (table != Outcome.SUCCESS) return table;
        }
        return com.swishhyy.artificialsovereignty.world.crafting.GridCraft.craft(level, actor.getInventory(), size, args.get("grid"), args.get("item"));
    }

    /** Like a player, 3x3 recipes need a crafting table: stand at one, walk to one nearby, or put down a carried or newly made one. */
    private Outcome atCraftingTable(Map<String, String> args) {
        BlockPos nearest = null;
        int reach = com.swishhyy.artificialsovereignty.world.crafting.WorkstationReach.WALK;
        for (BlockPos p : BlockPos.betweenClosed(actor.blockPosition().offset(-reach, -4, -reach), actor.blockPosition().offset(reach, 4, reach)))
            if (loaded(p) && level.getBlockState(p).is(Blocks.CRAFTING_TABLE)
                && (nearest == null || p.distSqr(actor.blockPosition()) < nearest.distSqr(actor.blockPosition()))) nearest = p.immutable();
        if (nearest != null) return navigate(nearest, 3);
        BlockPos spot = tableSpot();
        if (spot == null && args.containsKey("storage") && context != null) { // away from home: craft beside the storage
            String storage = args.get("storage");
            var site = com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.site(context, storage);
            Outcome walk = com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.walkTo(context, storage, site);
            if (walk != Outcome.SUCCESS) return walk;
        }
        if (spot == null) {
            report.accept("craft: this recipe needs a crafting_table within " + reach + " blocks, and none can be placed here; craft inside your claim.");
            return Outcome.FAILURE;
        }
        if (PhysicalInventory.count(actor.getInventory(), Items.CRAFTING_TABLE) == 0) {
            CraftPlan.Result table = CraftPlan.of("crafting_table", carriedCounts());
            if (!table.missing().isEmpty()) return gatherFor(args, "crafting_table", table.missing());
            if (!carryOut(table)) return Outcome.FAILURE;
        }
        Outcome placed = place(Map.of("item", "crafting_table", "x", "" + spot.getX(), "y", "" + spot.getY(), "z", "" + spot.getZ()));
        return placed == Outcome.SUCCESS ? Outcome.RUNNING : placed;
    }

    /** Free, solid, editable ground within two blocks for a crafting table; null when there is none. */
    private BlockPos tableSpot() {
        for (BlockPos p : BlockPos.betweenClosed(actor.blockPosition().offset(-2, -1, -2), actor.blockPosition().offset(2, 1, 2)))
            if (loaded(p) && mayEdit.test(p) && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender()
                && level.getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty()) return p.immutable();
        return null;
    }

    private Outcome furnace(Map<String, String> args) {
        BlockPos pos = position(args);
        if (!loaded(pos) || !mayEdit.test(pos) || !(level.getBlockState(pos).getBlock() instanceof AbstractFurnaceBlock)) return Outcome.FAILURE;
        Outcome approach = navigate(pos, 3);
        if (approach != Outcome.SUCCESS) return approach;
        if (!(level.getBlockEntity(pos) instanceof Container furnace)) return Outcome.FAILURE;
        Outcome outcome = FurnaceWork.operate(actor.getInventory(), furnace, args.get("operation"), item(args.get("item")));
        // As when a player takes furnace output, the stored smelting experience pops as real orbs for collect_experience.
        if (outcome == Outcome.SUCCESS && "collect".equals(args.get("operation"))
            && furnace instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity cooking) {
            cooking.getRecipesToAwardAndPopExperience(level, actor.position());
            // Popping does not clear the bank (only the player award does), so clear it or every collect pops it again.
            ((com.swishhyy.artificialsovereignty.mixin.FurnaceRecipesUsedAccessor) cooking).sovereignty$recipesUsed().clear();
        }
        return outcome;
    }

    private Outcome transfer(Map<String, String> args) {
        Item item = item(args.get("item"));
        int count = number(args, "count", 1, 1, 64);
        Container other;
        if ("chest".equals(args.get("target"))) {
            BlockPos pos = position(args);
            if (!loaded(pos) || !mayEdit.test(pos)) return Outcome.FAILURE;
            Outcome approach = navigate(pos, 3);
            if (approach != Outcome.SUCCESS) return approach;
            other = com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.containerAt(level, pos);
            if (other == null) return Outcome.FAILURE;
        } else {
            if (king == null || king == actor || king.level() != level) return Outcome.FAILURE;
            Outcome approach = navigate(king.blockPosition(), 3);
            if (approach != Outcome.SUCCESS) return approach;
            other = king.getInventory();
        }
        Container own = actor.getInventory();
        boolean take = "take".equals(args.get("direction"));
        boolean success = take ? PhysicalInventory.transfer(other, own, item, count) : PhysicalInventory.transfer(own, other, item, count);
        if (success && "chest".equals(args.get("target"))) {
            chestMoved = position(args);
            chestDelta = take ? -count : count;
        }
        return success ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private Outcome equip(Map<String, String> args) {
        Item item = item(args.get("item"));
        if (actor.getMainHandItem().is(item)) return Outcome.SUCCESS;
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).is(item)) return hold(slot) ? Outcome.SUCCESS : Outcome.FAILURE;
        report.accept("equip: carries no " + BuiltInRegistries.ITEM.getKey(item) + "; craft one or take it from storage first.");
        return Outcome.FAILURE;
    }

    /** Takes one item from the slot into the main hand; like a player, whatever was held goes back into the inventory. */
    private boolean hold(int slot) {
        var inventory = actor.getInventory();
        ItemStack held = actor.getMainHandItem();
        ItemStack taken = inventory.removeItem(slot, 1);
        if (!held.isEmpty() && !inventory.canAddItem(held)) {
            inventory.addItem(taken);
            report.accept("No room in the inventory for the held " + BuiltInRegistries.ITEM.getKey(held.getItem()) + ".");
            return false;
        }
        actor.setItemSlot(EquipmentSlot.MAINHAND, taken);
        if (!held.isEmpty()) inventory.addItem(held);
        return true;
    }

    /** Like a player, takes the carried item that breaks this block fastest into the hand, if it beats what is held. */
    private void holdBestFor(net.minecraft.world.level.block.state.BlockState state) {
        var inventory = actor.getInventory();
        float best = actor.getMainHandItem().getDestroySpeed(state);
        int slot = -1;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            float speed = inventory.getItem(i).getDestroySpeed(state);
            boolean needed = state.requiresCorrectToolForDrops() && !actor.getMainHandItem().isCorrectToolForDrops(state)
                && inventory.getItem(i).isCorrectToolForDrops(state);
            if (speed > best || slot < 0 && needed) {
                best = speed;
                slot = i;
            }
        }
        if (slot >= 0) hold(slot);
    }

    /** True when a hoe is in hand, taking a carried one into the hand first if needed. */
    private boolean holdHoe() {
        if (actor.getMainHandItem().is(net.minecraft.tags.ItemTags.HOES)) return true;
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).is(net.minecraft.tags.ItemTags.HOES)) return hold(slot);
        return false;
    }

    private Outcome build(Map<String, String> args) {
        Blueprint blueprint = blueprints.get(args.get("blueprint"));
        if (blueprint == null) {
            report.accept("build: the kingdom has no blueprint named " + args.get("blueprint") + "; its blueprints: " + new java.util.TreeSet<>(blueprints.keySet()) + ".");
            return Outcome.FAILURE;
        }
        blueprint = com.swishhyy.artificialsovereignty.world.construction.Sites.buildDesign(blueprints, args, report);
        if (blueprint == null) return Outcome.FAILURE;
        BlockPos anchor = position(args);
        // Every argument shapes the design or its placement, so any change (or another anchor) is another build.
        citizen.buildTarget(new java.util.TreeMap<>(args) + "@" + anchor.asLong());
        if (citizen.blueprintIndex >= blueprint.blocks().size()) { citizen.blueprintIndex = 0; return Outcome.SUCCESS; }
        var placement = blueprint.blocks().get(citizen.blueprintIndex);
        Orientation orientation = Orientation.parse(args.get("rotation"), args.get("mirror"));
        int[] offset = orientation.offset(placement.x(), placement.z());
        BlockPos pos = anchor.offset(offset[0], placement.y(), offset[1]);
        if (!loaded(pos) || !mayEdit.test(pos)) {
            report.accept("build: cannot place at " + pos.toShortString() + ": " + (loaded(pos)
                ? "the kingdom may not edit there (outside its founded claim, or protected)." : "that area is not loaded."));
            return Outcome.FAILURE;
        }
        Item requested = item(placement.item());
        if (!(requested instanceof BlockItem blockItem)) {
            report.accept("build: " + placement.item() + " in the blueprint is not a placeable block.");
            return Outcome.FAILURE;
        }
        if (level.getBlockState(pos).is(blockItem.getBlock())) {
            citizen.blueprintIndex++;
            return Outcome.RUNNING;
        }
        Map<String, String> placeArgs = new HashMap<>(Map.of("x", Integer.toString(pos.getX()), "y", Integer.toString(pos.getY()),
            "z", Integer.toString(pos.getZ()), "item", placement.item()));
        if (placement.facing() != null || !orientation.equals(Orientation.NONE))
            placeArgs.put("facing", orientation.facing(placement.facing() == null ? "north" : placement.facing()));
        Outcome result = place(placeArgs);
        if (result == Outcome.SUCCESS) {
            citizen.blueprintIndex++;
            citizen.actionTicks = 0;
            return Outcome.RUNNING;
        }
        if (result == Outcome.FAILURE) citizen.blueprintIndex = 0;
        return result;
    }

    private Outcome unequip() {
        var stack = actor.getMainHandItem();
        if (stack.isEmpty()) return Outcome.SUCCESS;
        var remainder = actor.getInventory().addItem(stack.copy());
        if (!remainder.isEmpty()) {
            actor.setItemSlot(EquipmentSlot.MAINHAND, remainder);
            return Outcome.FAILURE;
        }
        actor.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return Outcome.SUCCESS;
    }

    private Outcome sleep() {
        if (!actor.isSleeping()
            && !com.swishhyy.artificialsovereignty.behavior.ConditionCatalog.withinDayWindow(12541, 23460, level.getOverworldClockTime())
            && !level.isThundering()) {
            report.accept("sleep: it is daytime.");
            return Outcome.FAILURE;
        }
        if (citizen.bed == null) {
            report.accept("sleep: no bed is assigned to this citizen.");
            return Outcome.FAILURE;
        }
        if (citizen.bedDimension != null && !level.dimension().identifier().toString().equals(citizen.bedDimension)) {
            report.accept("sleep: the bed is in another dimension.");
            return Outcome.FAILURE;
        }
        BlockPos pos = BlockPos.of(Long.parseLong(citizen.bed));
        if (!loaded(pos) || !(level.getBlockState(pos).getBlock() instanceof BedBlock)) {
            report.accept("sleep: the bed at " + pos.toShortString() + (loaded(pos) ? " is gone." : " is in an unloaded area."));
            return Outcome.FAILURE;
        }
        Outcome approach = navigate(pos, 2); // navigate says why it cannot reach the bed
        if (approach != Outcome.SUCCESS) return approach;
        var state = level.getBlockState(pos);
        BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(BedBlock.FACING));
        if (actor.isSleeping()) {
            if (citizen.actionTicks < 20) return Outcome.RUNNING;
            actor.stopSleeping();
            citizen.lastSleptDay = level.getServer().overworld().getGameTime() / 24000L;
            return Outcome.SUCCESS;
        }
        if (actor.startSleeping(head)) return Outcome.RUNNING;
        report.accept("sleep: could not lie down in the bed at " + head.toShortString() + " (occupied or blocked).");
        return Outcome.FAILURE;
    }

    private Outcome interact(Map<String, String> args) {
        BlockPos pos = position(args);
        if (!loaded(pos) || !mayEdit.test(pos)) {
            report.accept("interact: " + pos.toShortString() + " is not loaded or outside the land you may change.");
            return Outcome.FAILURE;
        }
        Outcome approach = navigate(pos, 3);
        if (approach != Outcome.SUCCESS) return approach;
        String operation = args.get("operation");
        if ("till".equals(operation)) {
            // Pointing at the air, grass or flower on top of the soil means the soil under it, as for a player.
            if (level.getBlockState(pos).canBeReplaced() && mayEdit.test(pos.below())
                && (level.getBlockState(pos.below()).is(Blocks.DIRT) || level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)
                    || level.getBlockState(pos.below()).is(Blocks.DIRT_PATH))) pos = pos.below();
            var ground = level.getBlockState(pos);
            if (!(ground.is(Blocks.DIRT) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.DIRT_PATH))) {
                report.accept("till: " + BuiltInRegistries.BLOCK.getKey(ground.getBlock()) + " at " + pos.toShortString()
                    + " cannot be tilled; only dirt, grass_block or dirt_path.");
                return Outcome.FAILURE;
            }
            BlockPos above = pos.above();
            var cover = level.getBlockState(above);
            // Like a player, knock away grass or flowers on the block first; anything else must be cleared deliberately.
            if (!cover.isAir() && cover.canBeReplaced() && cover.getFluidState().isEmpty() && mayEdit.test(above))
                level.destroyBlock(above, true, actor);
            if (!level.getBlockState(above).isAir()) {
                report.accept("till: " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(above).getBlock()) + " stands on "
                    + pos.toShortString() + "; clear it first.");
                return Outcome.FAILURE;
            }
            if (!holdHoe()) {
                report.accept("till: carries no hoe; craft a wooden_hoe (2 planks, 2 sticks) or take one from storage.");
                return Outcome.FAILURE;
            }
            if (!level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), 3)) return Outcome.FAILURE;
            actor.getMainHandItem().hurtAndBreak(1, actor, EquipmentSlot.MAINHAND);
            return Outcome.SUCCESS;
        }
        if ("open".equals(operation) || "close".equals(operation)) {
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) {
                level.setBlock(pos, state.setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, "open".equals(operation)), 10);
                return Outcome.SUCCESS;
            }
            if (!(state.getBlock() instanceof DoorBlock door) || !door.type().canOpenByHand()) return Outcome.FAILURE;
            BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
            if (!loaded(other) || !mayEdit.test(other) || !level.getBlockState(other).is(door)) return Outcome.FAILURE;
            door.setOpen(actor, level, state, pos, "open".equals(operation));
            return Outcome.SUCCESS;
        }
        Item seed = switch (args.getOrDefault("operation", "")) {
            case "plant_wheat" -> Items.WHEAT_SEEDS;
            case "plant_carrot" -> Items.CARROT;
            case "plant_potato" -> Items.POTATO;
            case "plant_beetroot" -> Items.BEETROOT_SEEDS;
            default -> null;
        };
        if (!(seed instanceof BlockItem planting) || !(planting.getBlock() instanceof CropBlock crop))
            return Outcome.FAILURE;
        if (level.getBlockState(pos).is(Blocks.FARMLAND)) pos = pos.above();
        if (!loaded(pos) || !mayEdit.test(pos) || !level.getBlockState(pos).isAir()
            || !level.getBlockState(pos.below()).is(Blocks.FARMLAND)
            || !crop.defaultBlockState().canSurvive(level, pos)
            || PhysicalInventory.count(actor.getInventory(), seed) == 0) return Outcome.FAILURE;
        if (!level.setBlock(pos, crop.defaultBlockState(), 3)) return Outcome.FAILURE;
        PhysicalInventory.take(actor.getInventory(), seed, 1);
        return Outcome.SUCCESS;
    }

    private Outcome check(Map<String, String> args) {
        boolean result = switch (args.getOrDefault("condition", "inventory")) {
            case "inventory" -> PhysicalInventory.count(actor.getInventory(), item(args.get("item"))) >= number(args, "count", 1, 1, 512);
            case "has_bed" -> citizen.bed != null;
            case "health_below" -> actor.getHealth() < number(args, "health", 10, 1, 200);
            case "hostile_nearby" -> !level.getEntitiesOfClass(LivingEntity.class,
                actor.getBoundingBox().inflate(number(args, "radius", 12, 1, 32)),
                e -> e != actor && e.isAlive() && mayAttack.test(e)
                    && (!args.containsKey("name") || args.get("name").equals(e.getName().getString()))).isEmpty();
            case "hungry" -> citizen.hungerDays > 0;
            case "lava_nearby" -> com.swishhyy.artificialsovereignty.world.dimensions.DimensionConditions.lavaNearby(level, actor,
                number(args, "radius", 4, 1, com.swishhyy.artificialsovereignty.world.dimensions.DimensionConditions.MAX_LAVA_RADIUS));
            case "mob_nearby" -> com.swishhyy.artificialsovereignty.world.dimensions.DimensionConditions.mobNearby(level, actor, args.get("entity"),
                number(args, "radius", 16, 1, com.swishhyy.artificialsovereignty.world.dimensions.DimensionConditions.MAX_MOB_RADIUS));
            case "in_dimension" -> com.swishhyy.artificialsovereignty.world.dimensions.DimensionConditions.inDimension(level, args.get("dimension"));
            case "block" -> loaded(position(args)) && level.getBlockState(position(args)).is(block(args.get("block")));
            case "alert", "objective" -> com.swishhyy.artificialsovereignty.world.military.MilitaryConditions.test(args.get("condition"), actor, args);
            default -> throw new IllegalArgumentException("unknown condition '" + args.get("condition") + "'");
        };
        return result ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
