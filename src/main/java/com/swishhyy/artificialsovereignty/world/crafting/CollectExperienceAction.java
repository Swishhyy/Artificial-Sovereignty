package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.mixin.ExperienceOrbAccessor;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.ExperienceOrb;
import java.util.Map;

/**
 * Absorbs real experience orbs lying near the citizen into its bounded experience store, for the
 * enchanting table and anvil. Orbs that would exceed the cap are left where they are.
 */
public final class CollectExperienceAction implements WorldAction {
    private static final int DEFAULT_RADIUS = 4;
    private static final int MAX_RADIUS = 8;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = Arguments.integer(arguments, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        var actor = context.actor();
        int absorbed = 0;
        for (ExperienceOrb orb : context.level().getEntitiesOfClass(ExperienceOrb.class, actor.getBoundingBox().inflate(radius))) {
            int value = orb.getValue() * ((ExperienceOrbAccessor) orb).sovereignty$count();
            if (!orb.isAlive() || ExperienceLevels.accepted(context.citizen().experiencePoints, value) < value) continue;
            context.citizen().experiencePoints += value;
            absorbed += value;
            orb.discard();
        }
        if (absorbed == 0) return Outcome.FAILURE;
        context.report().accept("absorbed " + absorbed + " experience; level "
            + ExperienceLevels.levelOf(context.citizen().experiencePoints));
        return Outcome.SUCCESS;
    }
}
