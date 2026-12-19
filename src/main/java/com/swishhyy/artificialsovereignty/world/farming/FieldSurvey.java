package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.farming.FarmField;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import java.util.function.BiConsumer;

/**
 * Periodic count of every named field's loaded columns. Columns that lost their tillage since the last
 * survey (trampled or dug up) raise one field_damaged event per field so the King can order repairs.
 */
public final class FieldSurvey {
    private FieldSurvey() {}

    /** {@code events} receives (category, summary) and is expected to bring the King's review forward. */
    public static void run(MinecraftServer server, KingdomState kingdom, BiConsumer<String, String> events) {
        if (kingdom.farming == null || kingdom.farming().fields().isEmpty()) return;
        long day = server.overworld().getGameTime() / 24000L;
        for (var entry : kingdom.farming().fields().entrySet()) {
            FarmField field = entry.getValue();
            ServerLevel level = FieldColumns.level(server, field);
            if (level == null) continue;
            int tilled = 0, planted = 0, mature = 0, dry = 0, untilled = 0, unloaded = 0;
            for (int x = field.x1; x <= field.x2; x++)
                for (int z = field.z1; z <= field.z2; z++) {
                    FieldColumns.Column column = FieldColumns.read(level, x, z, field.y);
                    switch (column.kind()) {
                        case UNLOADED -> unloaded++;
                        case UNTILLED -> untilled++;
                        case EMPTY -> { }
                        case PLANTED -> planted++;
                        case MATURE -> { planted++; mature++; }
                    }
                    if (column.farmland()) tilled++;
                    if (column.dry()) dry++;
                }
            int lost = field.record(day, new FarmField.FieldCounts(tilled, planted, mature, dry, untilled, unloaded));
            if (lost > 0) events.accept("field_damaged", "Field " + entry.getKey() + " lost tillage on " + lost
                + " columns since the last survey (trampled or dug up); " + field.describe(day));
        }
    }
}
