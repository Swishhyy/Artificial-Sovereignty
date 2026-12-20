package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.ScoutReport;
import com.swishhyy.artificialsovereignty.military.Sighting;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.players.Citizens;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * "scout": counts what the scout can see from where it stands (line of sight, within radius): people of
 * each other kingdom and how many carry a weapon, a foreign King in sight, players and monsters, and,
 * inside a foreign claim, the containers and beds close around it. One look feeds both the military
 * intel list and the dated per-kingdom reconnaissance reports; positions are only what was seen now.
 */
public final class ScoutAction implements WorldAction {
    private static final int MIN_RADIUS = 8;
    private static final int MAX_RADIUS = (int) Engagement.SIGHT_RANGE;
    private static final int DEFAULT_RADIUS = 16;
    /** Containers and beds are only counted this close, where a scout could see into the buildings. */
    public static final int STRUCTURE_RADIUS = 8;
    private static final int STRUCTURE_HEIGHT = 4;

    private static final class Seen {
        int people, armed;
        Integer kingX, kingZ;
    }

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        Villager actor = context.actor();
        ServerLevel level = context.level();
        Realm realm = WarZone.realm();
        Map<String, Seen> foreign = new TreeMap<>();
        int players = 0;
        int monsters = 0;
        for (LivingEntity seen : level.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
                entity -> entity != actor && entity.isAlive() && actor.distanceTo(entity) <= radius && actor.hasLineOfSight(entity))) {
            if (seen instanceof Player player) {
                if (!player.isSpectator()) players++;
                continue;
            }
            if (seen instanceof Enemy) {
                monsters++;
                continue;
            }
            String kingdom = realm.kingdomOf(seen.getUUID().toString());
            if (kingdom == null || kingdom.equals(context.kingId())) continue;
            Seen counts = foreign.computeIfAbsent(kingdom, unused -> new Seen());
            counts.people++;
            if (armed(seen.getMainHandItem())) counts.armed++;
            if (Citizens.isKing(seen)) {
                counts.kingX = seen.getBlockX();
                counts.kingZ = seen.getBlockZ();
            }
        }
        BlockPos at = actor.blockPosition();
        String owner = SovereigntyGame.claimOwnerAt(level, at);
        boolean inForeignClaim = owner != null && !owner.equals(context.kingId());
        int[] structures = inForeignClaim ? structures(level, at) : new int[2];
        if (inForeignClaim) foreign.computeIfAbsent(owner, unused -> new Seen());
        long day = context.server().overworld().getGameTime() / 24000L;
        String dimension = level.dimension().identifier().toString();
        ForeignAffairs affairs = context.kingdom().relations().foreign();
        StringBuilder summary = new StringBuilder();
        int finalPlayers = players;
        foreign.forEach((kingdom, counts) -> {
            boolean inClaim = kingdom.equals(owner);
            ScoutReport report = new ScoutReport(day, at.getX(), at.getZ(), dimension, counts.people, counts.armed,
                counts.kingX, counts.kingZ, inClaim ? structures[0] : 0, inClaim ? structures[1] : 0, finalPlayers);
            affairs.report(kingdom, report);
            affairs.contact(kingdom, day);
            summary.append(kingdom).append(' ').append(counts.people).append(" (").append(counts.armed).append(" armed")
                .append(counts.kingX == null ? "" : ", King in sight").append("), ");
        });
        if (inForeignClaim && structures[0] + structures[1] > 0)
            summary.append("inside ").append(owner).append("'s claim ").append(structures[0]).append(" containers and ")
                .append(structures[1]).append(" beds nearby, ");
        summary.append(players).append(" player(s), ").append(monsters).append(" monster(s)");
        context.kingdom().military().report(new Sighting(day, context.citizen().uuid, actor.getBlockX(), actor.getBlockZ(),
            dimension, summary.toString()));
        return Outcome.SUCCESS;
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
