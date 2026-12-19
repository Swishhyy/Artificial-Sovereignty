package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Prisoner;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Comparator;
import java.util.Map;

/**
 * "capture": take a citizen (never a King) of a kingdom we declared war on prisoner without killing it.
 * The captor strikes only blows that cannot be lethal; once the target is beaten (low health) it yields and
 * walks beside its captor instead of working, until released, its captor falls or it slips 16 blocks away.
 * Needs warfare.json allowCapture.
 */
public final class CaptureAction implements WorldAction {
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = 16;
    private static final int DEFAULT_RADIUS = 12;
    /** A citizen at or below this health yields. */
    static final double YIELD_HEALTH = 6;
    /** Covers enchantment bonuses on top of the weapon's base damage, so the last blow is never lethal. */
    private static final double DAMAGE_MARGIN = 3;
    private static final double SEIZE_REACH = 3;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!WarfareSettings.active().allowCapture()) throw new IllegalArgumentException("the server does not allow taking prisoners");
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        Villager actor = context.actor();
        Military military = context.kingdom().military();
        Realm realm = WarZone.realm();
        Villager target = context.level().getEntitiesOfClass(Villager.class, actor.getBoundingBox().inflate(radius),
                villager -> villager.isAlive() && actor.distanceTo(villager) <= radius && actor.hasLineOfSight(villager)
                    && context.mayAttack().test(villager) && !Captivity.isPrisoner(villager)
                    && Captivity.citizen(villager.getUUID().toString()) != null
                    && military.wars.containsKey(realm.kingdomOf(villager.getUUID().toString())))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (target == null) return Outcome.FAILURE;
        double damage = Engagement.attackDamage(actor.getMainHandItem()) + DAMAGE_MARGIN;
        if (target.getHealth() > Math.max(YIELD_HEALTH, damage)) {
            return Engagement.strike(context, target) == Outcome.FAILURE ? Outcome.FAILURE : Outcome.RUNNING;
        }
        Engagement.lowerShield(actor);
        if (actor.distanceTo(target) > SEIZE_REACH)
            return actor.getNavigation().moveTo(target, 1.0) ? Outcome.RUNNING : Outcome.FAILURE;
        Captivity.prune(military);
        if (military.prisoners.size() >= Military.MAX_PRISONERS) {
            context.report().accept("Capture: the kingdom already holds " + Military.MAX_PRISONERS + " prisoners; release some first");
            return Outcome.FAILURE;
        }
        String uuid = target.getUUID().toString();
        String origin = realm.kingdomOf(uuid);
        CitizenState prisoner = Captivity.citizen(uuid);
        prisoner.captor = context.citizen().uuid;
        prisoner.currentAction = null;
        target.getNavigation().stop();
        military.prisoners.put(uuid, new Prisoner(origin, context.citizen().uuid, context.server().overworld().getGameTime() / 24000L));
        WarZone.announce(context, origin, "took citizen " + Engagement.shortId(uuid) + " of " + origin + " prisoner");
        return Outcome.SUCCESS;
    }
}
