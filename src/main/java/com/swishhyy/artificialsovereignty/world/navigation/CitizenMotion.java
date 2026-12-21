package com.swishhyy.artificialsovereignty.world.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Per-tick body control for managed villagers, whose vanilla brain (and with it swimming and door
 * handling) is switched off. Runs on the server thread from the villager's own AI step: floats in
 * water, opens doors on its path where the kingdom may edit and closes them behind, and runs the
 * one {@link MotionTask} a primitive installed.
 */
public final class CitizenMotion {
    /** Vanilla's swim behaviour jumps on 80% of ticks while submerged. */
    private static final float FLOAT_CHANCE = 0.8f;
    /** Door permission from the latest action step lapses after this many ticks without another step. */
    private static final int AUTHORIZATION_TICKS = 200;
    /** A task whose primitive stopped polling it (the state machine moved on) is dropped after this many ticks. */
    private static final int TASK_POLL_TICKS = 100;

    private static final class Body {
        Predicate<BlockPos> mayEdit = pos -> false;
        long authorizedTick;
        final Set<BlockPos> opened = new HashSet<>();
        MotionTask task;
        long taskPolledTick;
    }

    private static final Map<UUID, Body> BODIES = new HashMap<>();

    private CitizenMotion() {}

    /** Called whenever a primitive step runs, with the kingdom's live edit rule for this citizen. */
    public static void authorize(Citizen villager, Predicate<BlockPos> mayEdit, long tick) {
        Body body = BODIES.computeIfAbsent(villager.getUUID(), ignored -> new Body());
        body.mayEdit = mayEdit;
        body.authorizedTick = tick;
    }

    /** Runs every tick for a managed villager, before vanilla applies its move, look and jump controls. */
    public static void tick(ServerLevel level, Citizen villager) {
        if (villager.getVehicle() == null && (villager.isInLava() || villager.isInWater()
            && villager.getFluidHeight(FluidTags.WATER) > villager.getFluidJumpThreshold())
            && villager.getRandom().nextFloat() < FLOAT_CHANCE) villager.getJumpControl().jump();
        Body body = BODIES.get(villager.getUUID());
        if (body == null) return;
        long now = level.getServer().getTickCount();
        boolean authorized = now - body.authorizedTick <= AUTHORIZATION_TICKS;
        if (authorized) Passage.openAlongPath(level, villager, body.mayEdit, body.opened);
        Passage.closeBehind(level, villager, body.opened);
        if (body.task != null) {
            if (now - body.taskPolledTick > TASK_POLL_TICKS) body.task = null;
            else if (body.task.status() == MotionTask.Status.RUNNING) body.task.tick(level, villager);
        }
        if (!authorized && body.opened.isEmpty() && body.task == null) BODIES.remove(villager.getUUID());
    }

    /** Installs a task, replacing any other. The caller polls it with {@link #task}. */
    static void start(Citizen villager, MotionTask task) {
        Body body = BODIES.computeIfAbsent(villager.getUUID(), ignored -> new Body());
        body.task = task;
        body.taskPolledTick = villager.level().getServer().getTickCount();
    }

    /** The running task if it is of the given type, refreshing its lease; null otherwise. */
    static <T extends MotionTask> T task(Citizen villager, Class<T> type) {
        Body body = BODIES.get(villager.getUUID());
        if (body == null || !type.isInstance(body.task)) return null;
        body.taskPolledTick = villager.level().getServer().getTickCount();
        return type.cast(body.task);
    }

    static void stop(Citizen villager) {
        Body body = BODIES.get(villager.getUUID());
        if (body != null) body.task = null;
    }

    /** Opens a closed fence gate beside the villager toward its goal; vanilla never paths through closed gates. */
    static boolean openGateToward(ServerLevel level, Citizen villager, BlockPos goal) {
        Body body = BODIES.get(villager.getUUID());
        return body != null && Passage.openGateToward(level, villager, goal, body.mayEdit, body.opened);
    }

    public static void clear() {
        BODIES.clear();
    }
}
