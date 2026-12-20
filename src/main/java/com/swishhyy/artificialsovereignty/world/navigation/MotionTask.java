package com.swishhyy.artificialsovereignty.world.navigation;

import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/**
 * Body movement that needs steering every tick (climbing, pillaring, paddling), installed by a primitive
 * and run by {@link CitizenMotion}. The primitive reads {@link #status} on its own, slower, steps.
 */
abstract class MotionTask {
    enum Status { RUNNING, DONE, FAILED }

    private Status status = Status.RUNNING;
    private String failure;

    /** One tick of steering; call {@link #done} or {@link #fail} to finish. */
    abstract void tick(ServerLevel level, Citizen actor);

    final Status status() {
        return status;
    }

    final String failure() {
        return failure;
    }

    final void done() {
        status = Status.DONE;
    }

    final void fail(String reason) {
        status = Status.FAILED;
        failure = reason;
    }
}
