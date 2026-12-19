package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import java.util.Map;
import java.util.Set;

/**
 * Keeps two workers of a kingdom from mining, harvesting, felling or using the same block at once. The block
 * is the explicit x,y,z or the remembered target (with dx/dy/dz); actions without either are not claimed.
 */
final class WorkTargets {
    static final Set<String> CLAIMED_ACTIONS = Set.of("mine_block", "harvest", "harvest_plant", "fell_tree", "furnace");
    private static final int MAX_OFFSET = 16;

    private WorkTargets() {}

    static void claim(KingdomState kingdom, CitizenState citizen, String holder, String action, Map<String, String> arguments, long tick) {
        if (!CLAIMED_ACTIONS.contains(action)) return;
        BlockPos target = target(citizen, arguments);
        if (target == null) return;
        String other = kingdom.management().targets().claim(holder, target.asLong(), tick);
        if (other != null)
            throw new IllegalArgumentException(action + ": block " + target.toShortString() + " is already being worked by citizen "
                + other.substring(0, Math.min(8, other.length())) + "; find_block another target or wait");
    }

    static void release(KingdomState kingdom, String holder) {
        if (kingdom.management != null) kingdom.management.targets().release(holder);
    }

    private static BlockPos target(CitizenState citizen, Map<String, String> arguments) {
        try {
            if (arguments.containsKey("x") && arguments.containsKey("y") && arguments.containsKey("z"))
                return new BlockPos(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("y")), Integer.parseInt(arguments.get("z")));
            if (citizen.targetBlock == null) return null;
            return BlockPos.of(citizen.targetBlock).offset(offset(arguments, "dx"), offset(arguments, "dy"), offset(arguments, "dz"));
        } catch (NumberFormatException malformed) {
            // The action itself reports malformed coordinates; there is nothing to claim.
            return null;
        }
    }

    private static int offset(Map<String, String> arguments, String key) {
        int value = arguments.containsKey(key) ? Integer.parseInt(arguments.get(key)) : 0;
        return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, value));
    }
}
