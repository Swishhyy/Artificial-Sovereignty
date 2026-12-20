package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Citizens who do not work this step: detained citizens walk (never teleport) to the prison and wait
 * there; rebels strike where they stand. Their behavior resumes from its saved state afterwards.
 */
final class CitizenCustody {
    private static final double PRISON_WALK_SPEED = 0.6;

    private CitizenCustody() {}

    static boolean hold(MinecraftServer server, KingdomState state, CitizenState citizen, Villager villager) {
        long day = CivicWorld.day(server);
        if (state.civic().justice.citizenDetained(citizen.uuid, day)) {
            walkToPrison(state.government.polity().prison, villager);
            return true;
        }
        if (state.civic().politics.rebel(citizen.uuid)) {
            villager.getNavigation().stop();
            return true;
        }
        return false;
    }

    private static void walkToPrison(Polity.Prison prison, Villager villager) {
        if (prison == null) {
            villager.getNavigation().stop();
            return;
        }
        boolean inside = prison.contains(villager.level().dimension().identifier().toString(),
            villager.getBlockX(), villager.getBlockY(), villager.getBlockZ());
        if (inside || !prison.dimension().equals(villager.level().dimension().identifier().toString())) {
            villager.getNavigation().stop();
            return;
        }
        if (villager.getNavigation().isDone())
            villager.getNavigation().moveTo(prison.x() + .5, prison.y(), prison.z() + .5, PRISON_WALK_SPEED);
    }
}
