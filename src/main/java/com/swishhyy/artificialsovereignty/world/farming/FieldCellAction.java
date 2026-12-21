package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.farming.FarmField;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.Map;

/**
 * field_cell: remembers the nearest loaded column of a named field that needs the given work, so the
 * next primitive (interact till/plant, harvest, harvest_plant, use_bucket) can act on it. Fails when none does.
 * untilled, empty and dry remember the soil block; mature remembers the plant.
 */
public final class FieldCellAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String name = args.get("field");
        Map<String, FarmField> fields = context.kingdom().farming().fields();
        FarmField field = fields.get(name);
        // With a single field there is no doubt which one was meant.
        if (field == null && fields.size() == 1) field = fields.values().iterator().next();
        if (field == null) throw new IllegalArgumentException("Unknown field " + name + (fields.isEmpty()
            ? "; define one with the fields decision first" : "; your fields are " + fields.keySet()));
        String need = args.getOrDefault("need", "empty");
        if (!need.matches("untilled|empty|mature|dry")) throw new IllegalArgumentException("need must be untilled, empty, mature or dry");
        ServerLevel level = context.level();
        if (!level.dimension().identifier().toString().equals(field.dimension)) return Outcome.FAILURE;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = field.x1; x <= field.x2; x++)
            for (int z = field.z1; z <= field.z2; z++) {
                FieldColumns.Column column = FieldColumns.read(level, x, z, field.y);
                boolean wanted = switch (need) {
                    case "untilled" -> column.kind() == FieldColumns.Kind.UNTILLED;
                    case "empty" -> column.kind() == FieldColumns.Kind.EMPTY;
                    case "mature" -> column.kind() == FieldColumns.Kind.MATURE;
                    default -> column.dry();
                };
                if (!wanted) continue;
                BlockPos pos = new BlockPos(x, need.equals("mature") ? field.y + 1 : field.y, z);
                if (!context.mayEdit().test(pos)) continue;
                double distance = context.actor().distanceToSqr(x + .5, field.y, z + .5);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pos;
                }
            }
        context.citizen().targetBlock = best == null ? null : best.asLong();
        return best == null ? Outcome.FAILURE : Outcome.SUCCESS;
    }
}
