package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.ScoutReport;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.players.Citizens;
import com.swishhyy.artificialsovereignty.world.players.KingdomHost;
import com.swishhyy.artificialsovereignty.world.players.PlayerInteractions;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * "reconnoiter": counts the foreign citizens, armed citizens and players this citizen can see, notes a
 * foreign King in sight and, inside a foreign claim, the containers and beds close around it. Only
 * what is in line of sight now; the report is dated and goes stale.
 */
public final class ReconnoiterAction implements WorldAction {
    public static final int DEFAULT_RADIUS = 24;
    public static final int MIN_RADIUS = 8;
    /** Containers and beds are only counted this close, where a scout could see into the buildings. */
    public static final int STRUCTURE_RADIUS = 8;
    private static final int STRUCTURE_HEIGHT = 4;
    private static final class Sighting {
        int citizens, armed;
        Integer kingX, kingZ;
    }

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = radius(arguments.get("radius"));
        Villager actor = context.actor();
        ServerLevel level = context.level();
        KingdomHost host = PlayerInteractions.host();
        Map<String, Sighting> seen = new LinkedHashMap<>();
        for (Villager villager : level.getEntitiesOfClass(Villager.class, actor.getBoundingBox().inflate(radius),
                other -> other != actor && other.isAlive() && actor.distanceTo(other) <= radius && actor.hasLineOfSight(other))) {
            String kingdom = host.kingdomOf(villager);
            if (kingdom == null || kingdom.equals(context.kingId())) continue;
            Sighting sighting = seen.computeIfAbsent(kingdom, unused -> new Sighting());
            sighting.citizens++;
            if (armed(villager.getMainHandItem())) sighting.armed++;
            if (Citizens.isKing(villager)) {
                sighting.kingX = villager.getBlockX();
                sighting.kingZ = villager.getBlockZ();
            }
        }
        int players = level.getEntitiesOfClass(Player.class, actor.getBoundingBox().inflate(radius),
            player -> !player.isSpectator() && actor.distanceTo(player) <= radius && actor.hasLineOfSight(player)).size();
        BlockPos at = actor.blockPosition();
        String owner = SovereigntyGame.claimOwnerAt(level, at);
        int[] structures = owner == null || owner.equals(context.kingId()) ? new int[2] : structures(level, at);
        if (owner != null && !owner.equals(context.kingId())) seen.computeIfAbsent(owner, unused -> new Sighting());
        long day = context.server().overworld().getGameTime() / 24000L;
        String dimension = level.dimension().identifier().toString();
        ForeignAffairs foreign = context.kingdom().relations().foreign();
        StringBuilder summary = new StringBuilder("Scout report:");
        seen.forEach((kingdom, sighting) -> {
            boolean inClaim = kingdom.equals(owner);
            ScoutReport report = new ScoutReport(day, at.getX(), at.getZ(), dimension, sighting.citizens, sighting.armed,
                sighting.kingX, sighting.kingZ, inClaim ? structures[0] : 0, inClaim ? structures[1] : 0, players);
            foreign.report(kingdom, report);
            foreign.contact(kingdom, day);
            summary.append(' ').append(kingdom).append(": ").append(report.summary(day)).append(';');
        });
        context.report().accept(seen.isEmpty() ? "Scout saw no foreign people from " + at.getX() + "," + at.getZ() : summary.toString());
        return Outcome.SUCCESS;
    }

    private static int radius(String value) {
        if (value == null) return DEFAULT_RADIUS;
        int radius;
        try {
            radius = Integer.parseInt(value);
        } catch (NumberFormatException malformed) {
            throw new IllegalArgumentException("reconnoiter radius must be a whole number " + MIN_RADIUS + "-" + DEFAULT_RADIUS);
        }
        if (radius < MIN_RADIUS || radius > DEFAULT_RADIUS)
            throw new IllegalArgumentException("reconnoiter radius must be " + MIN_RADIUS + "-" + DEFAULT_RADIUS);
        return radius;
    }

    /** Containers and bed heads in loaded blocks near the scout. */
    private static int[] structures(ServerLevel level, BlockPos at) {
        int containers = 0, beds = 0;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-STRUCTURE_RADIUS, -STRUCTURE_HEIGHT, -STRUCTURE_RADIUS),
                at.offset(STRUCTURE_RADIUS, STRUCTURE_HEIGHT, STRUCTURE_RADIUS))) {
            if (!level.hasChunkAt(pos)) continue;
            if (level.getBlockEntity(pos) instanceof Container) containers++;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) beds++;
        }
        return new int[] {containers, beds};
    }

    private static boolean armed(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.endsWith("_sword") || path.endsWith("_axe") || path.endsWith("_spear")
            || path.equals("bow") || path.equals("crossbow") || path.equals("trident") || path.equals("mace");
    }
}
