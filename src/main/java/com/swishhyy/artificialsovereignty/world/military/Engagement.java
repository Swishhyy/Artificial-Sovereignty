package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.WeaponTiming;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Holder;
import java.util.Comparator;

/**
 * Equipment-aware combat shared by the military primitives. Targets are only ever chosen from loaded,
 * visible entities near the citizen, and every blow or shot re-checks the kingdom's attack permission.
 */
public final class Engagement {
    /** How far a citizen can legitimately see a target; nothing beyond it is ever chosen or chased. */
    static final double SIGHT_RANGE = 24;
    /** Reach of a weapon without an attack_range component (swords, axes, bare hands). */
    private static final double DEFAULT_REACH = 3.0;
    /** How far a fighter steps back when a long weapon's target is inside its minimum reach. */
    private static final double BACK_OFF = 2;
    /** Below this distance a ranged fighter closes to melee rather than drawing. */
    private static final double POINT_BLANK = 4;
    private static final double CHASE_SPEED = 1.0;
    /** Skeleton-like shot: vanilla mob bow power, velocity and normal-difficulty spread. */
    private static final float BOW_POWER = 1.0f;
    private static final float SHOT_VELOCITY = 1.6f;
    private static final float SHOT_INACCURACY = 6.0f;
    private static final double BYSTANDER_MARGIN = 0.3;
    private static final float LOOK_SPEED = 30f;
    /** An aim older than the draw plus this many ticks was abandoned and starts over. */
    private static final int STALE_AIM_TICKS = 40;

    private Engagement() {}

    /** Nearest permitted, living, visible entity within {@code radius} of {@code center} and in sight of the actor. */
    static LivingEntity nearestTarget(ActionContext context, Vec3 center, double radius, String name) {
        Citizen actor = context.actor();
        return context.level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> entity != actor && entity.isAlive() && entity.distanceToSqr(center) <= radius * radius && !Captivity.isPrisoner(entity)
                    && actor.distanceTo(entity) <= SIGHT_RANGE && (name == null || name.equals(entity.getName().getString()))
                    && context.mayAttack().test(entity) && actor.hasLineOfSight(entity))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
    }

    /** Shoots when holding a loaded ranged weapon at a distance, otherwise fights in melee. */
    static Outcome engage(ActionContext context, LivingEntity target) {
        Citizen actor = context.actor();
        if (isRanged(actor.getMainHandItem()) && arrowSlot(actor) >= 0 && actor.distanceTo(target) > POINT_BLANK)
            return shoot(context, target);
        return strike(context, target);
    }

    /**
     * One melee blow with the held item's real attack damage, after its attack-speed cooldown, within the
     * weapon's vanilla reach (spears reach farther but not point-blank). An offhand shield is raised while
     * closing in and between blows, and lowered to strike.
     */
    public static Outcome strike(ActionContext context, LivingEntity target) {
        Citizen actor = context.actor();
        ServerLevel level = context.level();
        drawWeapon(actor);
        ItemStack weapon = actor.getMainHandItem();
        AttackRange range = weapon.get(DataComponents.ATTACK_RANGE);
        double reach = range == null ? DEFAULT_REACH : range.effectiveMaxRange(actor);
        double distance = edgeDistance(actor, target);
        if (distance > reach) {
            raiseShield(actor);
            boolean moving = actor.getNavigation().moveTo(target, CHASE_SPEED);
            return (moving || actor.getNavigation().isInProgress()) ? Outcome.RUNNING : Outcome.FAILURE;
        }
        if (range != null && distance < range.effectiveMinRange(actor)) {
            Vec3 away = actor.position().add(actor.position().subtract(target.position()).normalize().scale(BACK_OFF));
            return actor.getNavigation().moveTo(away.x, away.y, away.z, CHASE_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
        }
        actor.getNavigation().stop();
        actor.getLookControl().setLookAt(target, LOOK_SPEED, LOOK_SPEED);
        if (!actor.hasLineOfSight(target) || !context.mayAttack().test(target)) return Outcome.FAILURE;
        CombatState state = CombatState.of(context.citizen());
        long now = level.getGameTime();
        int cooldown = WeaponTiming.cooldownTicks(attribute(weapon, Attributes.ATTACK_SPEED, WeaponTiming.BASE_ATTACK_SPEED));
        if (!WeaponTiming.ready(now, state.lastStrikeTick, cooldown)) {
            raiseShield(actor);
            return Outcome.RUNNING;
        }
        lowerShield(actor);
        actor.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        DamageSource source = actor.damageSources().mobAttack(actor);
        float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source,
            (float) attribute(weapon, Attributes.ATTACK_DAMAGE, WeaponTiming.BASE_ATTACK_DAMAGE));
        state.lastStrikeTick = now;
        // A blow absorbed by the target's invulnerability frames (e.g. a squadmate just hit it) is not a failure.
        if (!target.hurtServer(level, source, damage)) return Outcome.RUNNING;
        if (!weapon.isEmpty()) {
            weapon.hurtEnemy(target, actor);
            weapon.postHurtEnemy(target, actor);
        }
        if (target.isDeadOrDying())
            context.kingdom().military().recordCombat(level.getServer().overworld().getGameTime() / 24000L,
                shortId(context.citizen().uuid) + " defeated " + target.getName().getString() + " with " + describe(weapon));
        return Outcome.SUCCESS;
    }

    /**
     * Draws the held bow (or charges the crossbow), then releases one real arrow from inventory as a projectile.
     * Refuses while anyone it may not attack stands in the line of fire.
     */
    static Outcome shoot(ActionContext context, LivingEntity target) {
        Citizen actor = context.actor();
        ServerLevel level = context.level();
        ItemStack weapon = actor.getMainHandItem();
        if (!isRanged(weapon)) throw new IllegalArgumentException("shoot needs a bow or crossbow in hand");
        int slot = arrowSlot(actor);
        if (slot < 0) {
            context.report().accept(shortId(context.citizen().uuid) + " has no arrows to shoot");
            return Outcome.FAILURE;
        }
        actor.getNavigation().stop();
        lowerShield(actor);
        actor.getLookControl().setLookAt(target, LOOK_SPEED, LOOK_SPEED);
        CombatState state = CombatState.of(context.citizen());
        if (!actor.hasLineOfSight(target) || !context.mayAttack().test(target)) {
            state.aimStartedTick = CombatState.NEVER;
            return Outcome.FAILURE;
        }
        LivingEntity bystander = bystander(context, target);
        if (bystander != null) {
            context.report().accept("Held fire at " + target.getName().getString() + ": " + bystander.getName().getString() + " is in the line of fire");
            return Outcome.FAILURE;
        }
        long now = level.getGameTime();
        int draw = weapon.getItem() instanceof CrossbowItem ? WeaponTiming.CROSSBOW_CHARGE_TICKS : WeaponTiming.BOW_DRAW_TICKS;
        if (state.aimStartedTick == CombatState.NEVER || now - state.aimStartedTick > draw + STALE_AIM_TICKS) state.aimStartedTick = now;
        if (now - state.aimStartedTick < draw) return Outcome.RUNNING;
        state.aimStartedTick = CombatState.NEVER;
        ItemStack ammo = actor.getInventory().getItem(slot).split(1);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(actor, ammo, BOW_POWER, weapon);
        // The arrow came out of a real inventory, so whoever finds it may pick it back up.
        arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        double dx = target.getX() - actor.getX();
        double dy = target.getY(1.0 / 3.0) - arrow.getY();
        double dz = target.getZ() - actor.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, dx, dy + horizontal * arrow.getTrajectoryCorrectionFactor(), dz,
            SHOT_VELOCITY, SHOT_INACCURACY);
        FriendlyFireGuard.track(arrow, context.mayAttack());
        weapon.hurtAndBreak(1, actor, EquipmentSlot.MAINHAND);
        actor.getInventory().setChanged();
        return Outcome.SUCCESS;
    }

    /** Raises a held offhand shield (any item with vanilla blocks_attacks) so vanilla blocking applies. */
    static void raiseShield(Citizen actor) {
        if (!actor.isUsingItem() && actor.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)) actor.startUsingItem(InteractionHand.OFF_HAND);
    }

    /** Lowers a raised shield; called before striking or drawing and when a fight is over. */
    static void lowerShield(Citizen actor) {
        if (actor.isUsingItem() && actor.getUsedItemHand() == InteractionHand.OFF_HAND) actor.stopUsingItem();
    }

    static boolean isRanged(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    static int arrowSlot(Citizen actor) {
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).getItem() instanceof ArrowItem) return slot;
        return -1;
    }

    static String describe(ItemStack stack) {
        return stack.isEmpty() ? "bare hands" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    static String shortId(String uuid) {
        return uuid == null ? "king" : uuid.substring(0, Math.min(8, uuid.length()));
    }

    /** The held item's attribute value on a player-like base, since villagers have no attack attributes of their own. */
    /** Attack damage of a melee blow with {@code weapon} before armor and enchantments. */
    static double attackDamage(ItemStack weapon) {
        return attribute(weapon, Attributes.ATTACK_DAMAGE, WeaponTiming.BASE_ATTACK_DAMAGE);
    }

    private static double attribute(ItemStack weapon, Holder<Attribute> attribute, double base) {
        return weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(attribute, base, EquipmentSlot.MAINHAND);
    }

    /** A living entity the kingdom may not attack whose body crosses the straight line to the target. */
    private static LivingEntity bystander(ActionContext context, LivingEntity target) {
        Citizen actor = context.actor();
        Vec3 from = actor.getEyePosition();
        Vec3 to = target.getBoundingBox().getCenter();
        return context.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1),
                entity -> entity != actor && entity != target && entity.isAlive() && !context.mayAttack().test(entity)
                    && entity.getBoundingBox().inflate(BYSTANDER_MARGIN).clip(from, to).isPresent())
            .stream().findFirst().orElse(null);
    }

    /** Distance from the actor's eyes to the closest point on the target's bounding box. */
    private static double edgeDistance(Citizen actor, LivingEntity target) {
        Vec3 eye = actor.getEyePosition();
        AABB box = target.getBoundingBox();
        double cx = Math.clamp(eye.x, box.minX, box.maxX);
        double cy = Math.clamp(eye.y, box.minY, box.maxY);
        double cz = Math.clamp(eye.z, box.minZ, box.maxZ);
        return eye.distanceTo(new Vec3(cx, cy, cz));
    }

    /** Like a player, a fighter equips the strongest weapon it carries before striking. */
    private static void drawWeapon(Citizen actor) {
        ItemStack held = actor.getMainHandItem();
        double bestDamage = held.has(DataComponents.WEAPON) ? attackDamage(held) : Double.NEGATIVE_INFINITY;
        int bestSlot = -1;
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack candidate = inventory.getItem(slot);
            if (!candidate.has(DataComponents.WEAPON)) continue;
            double candidateDamage = attackDamage(candidate);
            if (candidateDamage > bestDamage) {
                bestDamage = candidateDamage;
                bestSlot = slot;
            }
        }
        if (bestSlot < 0) return;
        if (!held.isEmpty() && !inventory.canAddItem(held)) return;
        actor.setItemSlot(EquipmentSlot.MAINHAND, inventory.removeItem(bestSlot, 1));
        if (!held.isEmpty()) inventory.addItem(held);
    }
}
