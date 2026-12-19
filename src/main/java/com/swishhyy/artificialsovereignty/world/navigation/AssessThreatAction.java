package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.ThreatScore;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.monster.Enemy;
import java.util.Map;

/**
 * "assess_threat": succeeds when the visible hostiles within radius score at least at_least, so a
 * template can tell one stray zombie from an armed band and choose to fight, retreat or carry on.
 */
public final class AssessThreatAction implements WorldAction {
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = 32;
    private static final int DEFAULT_RADIUS = 16;
    private static final int MAX_SCORE = 200;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = NavigationArguments.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        int atLeast = NavigationArguments.bounded(arguments, "at_least", 1, 1, MAX_SCORE);
        var threats = ThreatSurvey.visible(context.actor(), radius, e -> e instanceof Enemy || context.mayAttack().test(e));
        return ThreatScore.score(threats, radius) >= atLeast ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
