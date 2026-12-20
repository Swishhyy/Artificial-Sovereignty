package com.swishhyy.artificialsovereignty.entity;

import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.navigation.CitizenMotion;
import com.swishhyy.artificialsovereignty.world.survival.SurvivalReflex;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A King or citizen: a player-sized humanoid with a player-sized inventory, real equipment slots and no
 * vanilla job AI. Its King's behavior graphs move it through {@link CitizenMotion}; this class only keeps
 * it afloat, looking about while idle, and saved.
 */
public class Citizen extends PathfinderMob implements InventoryCarrier {
    /** The size of a player's main inventory. */
    public static final int INVENTORY_SIZE = 36;
    private static final double MAX_HEALTH = 20;
    private static final double MOVEMENT_SPEED = 0.5;
    private static final double ATTACK_DAMAGE = 1;
    private static final double FOLLOW_RANGE = 48;
    private static final float REQUIRED_PATH_LENGTH = 48;

    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);

    public Citizen(EntityType<? extends Citizen> type, Level level) {
        super(type, level);
        // As vanilla villagers: paths may lead through doors (Passage opens them) and across water.
        getNavigation().setCanOpenDoors(true);
        getNavigation().setCanFloat(true);
        getNavigation().setRequiredPathLength(REQUIRED_PATH_LENGTH);
        // Walk to a log or ore itself: by default Minecraft moves a solid target up to the first air above it,
        // which for a tree trunk is the top of the tree, and sends the body climbing onto the canopy.
        if (getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation ground)
            ground.setCanPathToTargetsBelowSurface(true);
        // As vanilla villagers: keep away from fire and never path through it.
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16);
        setPathfindingMalus(PathType.FIRE, -1);
        setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, MAX_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
            .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
            .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE);
    }

    /**
     * Paths never plan a drop that hurts. Vanilla mobs with a target accept falls scaled by their health, which sent
     * fighting or hunting citizens off cliffs; a citizen is as careful as a player whatever it is doing.
     */
    @Override
    public int getMaxFallDistance() {
        // One block under the safe fall: a step taken at walking speed still lands without damage.
        return Math.max(1, getComfortableFallDistance(0.0F) - 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (SovereigntyGame.isControlled(this)) {
            SurvivalReflex.tick(level, this);
            CitizenMotion.tick(level, this);
        }
        super.customServerAiStep(level);
    }

    /** Players may not drag Kings or citizens around on a lead. */
    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public SimpleContainer getInventory() {
        return inventory;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        writeInventoryToTag(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        readInventoryFromTag(input);
    }
}
