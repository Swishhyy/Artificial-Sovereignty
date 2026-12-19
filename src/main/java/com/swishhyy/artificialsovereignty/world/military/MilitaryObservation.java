package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.Accord;
import com.swishhyy.artificialsovereignty.military.Alert;
import com.swishhyy.artificialsovereignty.military.Area;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Siege;
import com.swishhyy.artificialsovereignty.military.Sighting;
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
 * The King's "military" observation: wars and aims in both directions, sieges, accords, prisoners, transferred
 * territory and claims that overlap ours, reinforcement alerts and scout intel from our own citizens, then
 * platoons and squads with the equipment of loaded members (unloaded ones are reported as unknown, never as
 * dead or unarmed). Most important first, since the section is truncated.
 */
public final class MilitaryObservation {
    public static final int MAX_CHARACTERS = 3000;

    private MilitaryObservation() {}

    public static String render(ObservationContext context) {
        Military own = context.kingdom().military;
        long now = context.server().overworld().getGameTime();
        List<String> parts = new ArrayList<>();
        if (own != null && !own.wars.isEmpty()) parts.add("we declared war on " + own.wars + (own.warAims.isEmpty() ? "" : " with aims " + own.warAims));
        List<String> enemies = new ArrayList<>();
        List<String> besiegers = new ArrayList<>();
        List<String> offered = new ArrayList<>();
        List<String> captives = new ArrayList<>();
        for (var entry : context.kingdoms().entrySet()) {
            KingdomState other = entry.getValue();
            if (other == context.kingdom() || other.military == null) continue;
            String id = entry.getKey();
            Long day = other.military.wars.get(context.kingId());
            if (day != null) enemies.add(id + " (day " + day + (other.military.warAims.containsKey(context.kingId())
                ? ", aim: \"" + other.military.warAims.get(context.kingId()) + "\"" : "") + ")");
            Siege siege = other.military.sieges.get(context.kingId());
            if (siege != null && !siege.lapsed(now)) besiegers.add(id + ": " + siege.describe(now));
            for (Accord accord : other.military.accords.values())
                if (context.kingId().equals(accord.partner) && accord.status == Accord.Status.PROPOSED) offered.add(accord.toString());
            long held = other.military.prisoners.values().stream().filter(prisoner -> context.kingId().equals(prisoner.origin())).count();
            if (held > 0) captives.add(held + " held by " + id);
        }
        if (!enemies.isEmpty()) parts.add("war declared on us by " + enemies);
        if (!besiegers.isEmpty()) parts.add("our claim is besieged by " + besiegers);
        if (!offered.isEmpty()) parts.add("accords offered to us (answer with military.accords): " + offered);
        if (!captives.isEmpty()) parts.add("our citizens held prisoner: " + captives);
        if (own != null) ownRecords(context, own, now, parts);
        String disputes = disputes(context);
        if (!disputes.isEmpty()) parts.add("claims overlapping ours (disputed): " + disputes);
        if (own != null) {
            own.platoons.forEach((name, platoon) -> parts.add("platoon " + name + " officer " + Engagement.shortId(platoon.officer()) + " squads " + platoon.squads()));
            // Squads last: wars and combat matter most if the section is truncated.
            own.squads.forEach((name, squad) -> parts.add(squad(context, name, squad)));
        }
        return String.join(" | ", parts);
    }

    private static void ownRecords(ObservationContext context, Military own, long now, List<String> parts) {
        List<String> sieges = new ArrayList<>();
        own.sieges.forEach((target, siege) -> {
            if (!siege.lapsed(now)) sieges.add(target + ": " + siege.describe(now));
        });
        if (!sieges.isEmpty()) parts.add("our sieges: " + sieges);
        List<String> alerts = own.alerts.stream().filter(alert -> alert.live(now)).map(Alert::describe).toList();
        if (!alerts.isEmpty()) parts.add("reinforcement alerts: " + alerts);
        if (!own.prisoners.isEmpty()) {
            List<String> prisoners = new ArrayList<>();
            own.prisoners.forEach((uuid, prisoner) -> prisoners.add(uuid + " of " + prisoner.origin() + " held by "
                + Engagement.shortId(prisoner.captor()) + " since day " + prisoner.day()));
            parts.add("prisoners we hold (release with military.prisoners.release): " + prisoners);
        }
        if (!own.accords.isEmpty()) parts.add("our accords: " + own.accords.values().stream().map(Accord::toString).toList());
        if (!own.annexed.isEmpty()) parts.add("territory gained: " + own.annexed.stream().map(MilitaryObservation::area).toList());
        if (!own.ceded.isEmpty()) parts.add("territory given up: " + own.ceded.stream().map(MilitaryObservation::area).toList());
        if (!own.intel.isEmpty()) parts.add("scout intel: " + own.intel.stream().map(Sighting::describe).toList());
        if (!own.combat.isEmpty()) parts.add("recent combat: " + String.join("; ", own.combat));
    }

    private static String area(Area area) {
        return "half-width " + area.radius() + " at " + area.x() + "," + area.z() + " (" + area.other() + ")";
    }

    /** Other standing kingdoms whose claim square overlaps ours in the same dimension. */
    private static String disputes(ObservationContext context) {
        KingdomState own = context.kingdom();
        if (!own.claimEstablished) return "";
        int limit = context.config().world().maxClaimRadius();
        int ours = Math.min(own.government.radius, limit);
        List<String> overlapping = new ArrayList<>();
        for (var entry : context.kingdoms().entrySet()) {
            KingdomState other = entry.getValue();
            if (other == own || other.collapsed || !other.claimEstablished || !other.kingDimension.equals(own.kingDimension)) continue;
            int theirs = Math.min(other.government.radius, limit);
            if (Math.abs((long) other.centerX - own.centerX) <= ours + theirs && Math.abs((long) other.centerZ - own.centerZ) <= ours + theirs)
                overlapping.add(entry.getKey() + " centered " + other.centerX + "," + other.centerZ);
        }
        return String.join(", ", overlapping);
    }

    private static String squad(ObservationContext context, String name, Squad squad) {
        StringBuilder text = new StringBuilder("squad ").append(name);
        if (squad.leader() != null) text.append(" leader ").append(Engagement.shortId(squad.leader()));
        if (squad.rally() != null) text.append(" rally ").append(squad.rally().x()).append(',').append(squad.rally().y()).append(',').append(squad.rally().z());
        if (squad.formation() != null) text.append(" formation ").append(squad.formation().shape()).append('/').append(squad.formation().spacing());
        if (squad.objective() != null) text.append(" objective \"").append(squad.objective().text()).append('"')
            .append(squad.objective().place() == null ? "" : " place " + squad.objective().place())
            .append(squad.objective().king() == null ? "" : " king " + squad.objective().king());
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
        String ammunition = arrows > 0 ? ", arrows " + arrows : Engagement.isRanged(villager.getMainHandItem()) ? ", NO ARROWS" : "";
        String offhand = villager.getOffhandItem().isEmpty() ? "" : ", off hand " + Engagement.describe(villager.getOffhandItem());
        return Engagement.describe(villager.getMainHandItem()) + offhand + ", armor " + villager.getArmorValue()
            + ", hp " + (int) villager.getHealth() + "/" + (int) villager.getMaxHealth() + ammunition;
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
