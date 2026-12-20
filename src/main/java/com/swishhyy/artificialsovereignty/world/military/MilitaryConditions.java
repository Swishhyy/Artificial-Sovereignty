package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.Alert;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/**
 * check_condition cases for military orders: {@code alert} (a live reinforcement alert of the kingdom, optionally
 * within radius in this dimension) and {@code objective} (the citizen's squad has an objective, optionally
 * naming place=&lt;name&gt; or king=&lt;id&gt;).
 */
public final class MilitaryConditions {
    private static final int MAX_RADIUS = 128;

    private MilitaryConditions() {}

    public static boolean test(String condition, Citizen actor, Map<String, String> arguments) {
        Realm realm = SovereigntyGame.realm();
        String uuid = actor.getUUID().toString();
        String kingId = realm == null ? null : realm.kingdomOf(uuid);
        KingdomState kingdom = kingId == null ? null : realm.kingdoms().get(kingId);
        if (kingdom == null || kingdom.military == null) return false;
        Military military = kingdom.military;
        return switch (condition) {
            case "alert" -> {
                Alert alert = military.latestAlert(actor.level().getServer().overworld().getGameTime());
                if (alert == null || alert.by().equals(uuid)) yield false;
                if (!arguments.containsKey("radius")) yield true;
                int radius = GuardAction.bounded(arguments, "radius", MAX_RADIUS, 1, MAX_RADIUS);
                yield alert.dimension().equals(actor.level().dimension().identifier().toString())
                    && actor.distanceToSqr(alert.x() + .5, alert.y(), alert.z() + .5) <= (double) radius * radius;
            }
            case "objective" -> {
                String squad = military.squadOf(uuid);
                Squad.Objective objective = squad == null ? null : military.squads.get(squad).objective();
                yield objective != null
                    && (!arguments.containsKey("place") || arguments.get("place").equals(objective.place()))
                    && (!arguments.containsKey("king") || arguments.get("king").equals(objective.king()));
            }
            default -> throw new IllegalArgumentException("not a military condition: " + condition);
        };
    }
}
