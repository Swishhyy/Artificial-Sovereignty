package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * "throw_potion": throw one carried splash (or lingering) potion as a real vanilla projectile, either at the
 * nearest visible permitted enemy (holding the throw while anyone else would be inside the splash) or at the
 * thrower's own feet (beneficial potions only), e.g. to heal a squad standing together.
 */
public final class ThrowPotionAction implements WorldAction {
    static final int MIN_RANGE = 5;
    static final int MAX_RANGE = 10;
    private static final int DEFAULT_RANGE = 8;
    /** Vanilla splash reaches 4 blocks; the margin covers drift of an arcing throw. */
    private static final double SPLASH_RADIUS = 5;
    /** Witch-like throw: velocity, spread and arc lift. */
    private static final float THROW_VELOCITY = 0.75f;
    private static final float THROW_INACCURACY = 8f;
    private static final double ARC_LIFT = 0.2;
    private static final String SELF = "self";

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Villager actor = context.actor();
        ServerLevel level = context.level();
        var inventory = actor.getInventory();
        String effect = arguments.get("effect");
        int slot = Potions.find(inventory, Items.SPLASH_POTION, effect);
        if (slot < 0) slot = Potions.find(inventory, Items.LINGERING_POTION, effect);
        if (slot < 0) {
            context.report().accept(Engagement.shortId(context.citizen().uuid) + " has no splash or lingering potion" + (effect == null ? "" : " of " + effect));
            return Outcome.FAILURE;
        }
        PotionContents contents = inventory.getItem(slot).getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        Vec3 aim;
        if (SELF.equals(arguments.get("target"))) {
            for (MobEffectInstance instance : contents.getAllEffects())
                if (!instance.getEffect().value().isBeneficial()) throw new IllegalArgumentException("only beneficial potions may be thrown at your own feet");
            aim = actor.position();
        } else {
            int range = arguments.containsKey("range") ? Integer.parseInt(arguments.get("range")) : DEFAULT_RANGE;
            if (range < MIN_RANGE || range > MAX_RANGE) throw new IllegalArgumentException("range must be " + MIN_RANGE + "-" + MAX_RANGE);
            LivingEntity target = Engagement.nearestTarget(context, actor.position(), range, arguments.get("name"));
            if (target == null) return Outcome.FAILURE;
            LivingEntity bystander = bystander(context, target.position());
            if (bystander != null) {
                context.report().accept("Held a potion: " + bystander.getName().getString() + " is within the splash around " + target.getName().getString());
                return Outcome.FAILURE;
            }
            actor.getLookControl().setLookAt(target);
            aim = target.position().add(0, target.getBbHeight() / 2, 0);
        }
        ItemStack thrown = inventory.removeItem(slot, 1);
        AbstractThrownPotion potion = thrown.is(Items.LINGERING_POTION)
            ? new ThrownLingeringPotion(level, actor, thrown) : new ThrownSplashPotion(level, actor, thrown);
        double dx = aim.x - actor.getX();
        double dy = aim.y - actor.getEyeY();
        double dz = aim.z - actor.getZ();
        Projectile.spawnProjectileUsingShoot(potion, level, thrown, dx, dy + Math.sqrt(dx * dx + dz * dz) * ARC_LIFT, dz, THROW_VELOCITY, THROW_INACCURACY);
        inventory.setChanged();
        return Outcome.SUCCESS;
    }

    /** Anyone the kingdom may not attack (the thrower included) inside the splash around {@code point}. */
    private static LivingEntity bystander(ActionContext context, Vec3 point) {
        return context.level().getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(SPLASH_RADIUS),
                entity -> entity.isAlive() && entity.distanceToSqr(point) <= SPLASH_RADIUS * SPLASH_RADIUS && !context.mayAttack().test(entity))
            .stream().findFirst().orElse(null);
    }
}
