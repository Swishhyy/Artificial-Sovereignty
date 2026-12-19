package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.farming.FarmingRecord;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.farming.FoodSection;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Periodic count of the animals the King and loaded citizens can see around them, by species. */
public final class LivestockCensus {
    private LivestockCensus() {}

    public static void run(MinecraftServer server, KingdomState kingdom, Villager king) {
        List<Villager> watchers = new ArrayList<>();
        if (king != null) watchers.add(king);
        for (CitizenState worker : kingdom.workers) {
            Villager villager = FoodSection.loadedVillager(server, worker.uuid);
            if (villager != null && villager.isAlive()) watchers.add(villager);
        }
        if (watchers.isEmpty()) return;
        Set<UUID> counted = new HashSet<>();
        Map<String, FarmingRecord.Herd> herds = new TreeMap<>();
        for (Villager watcher : watchers)
            for (Animal animal : watcher.level().getEntitiesOfClass(Animal.class, watcher.getBoundingBox().inflate(Livestock.MAX_RADIUS),
                    animal -> animal.isAlive() && watcher.hasLineOfSight(animal))) {
                if (!counted.add(animal.getUUID())) continue;
                var herd = herds.computeIfAbsent(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath(), ignored -> new FarmingRecord.Herd());
                if (animal.isBaby()) herd.young++;
                else herd.adults++;
                if (animal.isLeashed()) herd.leashed++;
            }
        kingdom.farming().census(server.overworld().getGameTime() / 24000L, herds);
    }
}
