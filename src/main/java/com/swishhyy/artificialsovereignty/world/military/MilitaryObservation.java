package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ArrowItem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The King's "military" observation: own squads with the equipment of loaded members (unloaded ones are
 * reported as unknown, never as dead or unarmed), formal wars in both directions and recent combat.
 */
public final class MilitaryObservation {
    public static final int MAX_CHARACTERS = 2000;

    private MilitaryObservation() {}

    public static String render(ObservationContext context) {
        Military own = context.kingdom().military;
        List<String> parts = new ArrayList<>();
        if (own != null && !own.wars.isEmpty()) parts.add("we declared war on " + own.wars);
        List<String> enemies = new ArrayList<>();
        for (var entry : context.kingdoms().entrySet()) {
            KingdomState other = entry.getValue();
            if (other == context.kingdom() || other.military == null) continue;
            Long day = other.military.wars.get(context.kingId());
            if (day != null) enemies.add(entry.getKey() + " (day " + day + ")");
        }
        if (!enemies.isEmpty()) parts.add("war declared on us by " + enemies);
        if (own != null && !own.combat.isEmpty()) parts.add("recent combat: " + String.join("; ", own.combat));
        // Squads last: wars and combat matter most if the section is truncated.
        if (own != null) own.squads.forEach((name, squad) -> parts.add(squad(context, name, squad)));
        return String.join(" | ", parts);
    }

    private static String squad(ObservationContext context, String name, Squad squad) {
        StringBuilder text = new StringBuilder("squad ").append(name);
        if (squad.leader() != null) text.append(" leader ").append(Engagement.shortId(squad.leader()));
        if (squad.rally() != null) text.append(" rally ").append(squad.rally().x()).append(',').append(squad.rally().y()).append(',').append(squad.rally().z());
        text.append(':');
        for (String member : squad.members()) text.append(' ').append(Engagement.shortId(member)).append('=')
            .append(enrolled(context.kingdom(), member) ? equipment(context.server(), member) : "no longer a citizen").append(';');
        return text.toString();
    }

    private static boolean enrolled(KingdomState kingdom, String uuid) {
        return uuid.equals(kingdom.kingUuid) || kingdom.workers.stream().anyMatch(worker -> uuid.equals(worker.uuid));
    }

    private static String equipment(MinecraftServer server, String uuid) {
        Villager villager = loaded(server, uuid);
        if (villager == null || !villager.isAlive()) return "unknown (not loaded)";
        int arrows = 0;
        var inventory = villager.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).getItem() instanceof ArrowItem) arrows += inventory.getItem(slot).getCount();
        return Engagement.describe(villager.getMainHandItem()) + ", armor " + villager.getArmorValue()
            + ", hp " + (int) villager.getHealth() + "/" + (int) villager.getMaxHealth() + (arrows > 0 ? ", arrows " + arrows : "");
    }

    private static Villager loaded(MinecraftServer server, String rawUuid) {
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels())
            if (level.getEntity(uuid) instanceof Villager villager) return villager;
        return null;
    }
}
