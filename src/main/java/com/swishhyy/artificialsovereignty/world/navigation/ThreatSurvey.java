package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.ThreatScore;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.List;
import java.util.function.Predicate;

/** Hostiles an observer can actually see (loaded, alive, in line of sight, within radius), scored by {@link ThreatScore}. */
public final class ThreatSurvey {
    /** How far the King looks around itself for the observation. */
    private static final double KING_SIGHT = 24;

    private ThreatSurvey() {}

    static List<ThreatScore.Threat> visible(Citizen observer, double radius, Predicate<LivingEntity> hostile) {
        return observer.level().getEntitiesOfClass(LivingEntity.class, observer.getBoundingBox().inflate(radius),
                e -> e != observer && e.isAlive() && observer.distanceTo(e) <= radius && hostile.test(e) && observer.hasLineOfSight(e))
            .stream().map(e -> new ThreatScore.Threat(e instanceof Player, !e.getMainHandItem().isEmpty(), e.getHealth(), observer.distanceTo(e)))
            .toList();
    }

    /** The King's own view: monsters it can see right now, or null when none (or the King is not loaded). */
    public static String renderAroundKing(ObservationContext context) {
        if (context.king() == null) return null;
        List<ThreatScore.Threat> threats = visible(context.king(), KING_SIGHT, e -> e instanceof Enemy);
        if (threats.isEmpty()) return null;
        long armed = threats.stream().filter(ThreatScore.Threat::armed).count();
        double nearest = threats.stream().mapToDouble(ThreatScore.Threat::distance).min().orElseThrow();
        return threats.size() + " monsters in sight of your King (" + armed + " armed, nearest " + Math.round(nearest)
            + " blocks), threat score " + ThreatScore.score(threats, KING_SIGHT);
    }
}
