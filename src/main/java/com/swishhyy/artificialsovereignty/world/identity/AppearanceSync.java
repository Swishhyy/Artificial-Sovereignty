package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Outfit;
import com.swishhyy.artificialsovereignty.network.AppearanceDetailPayload;
import com.swishhyy.artificialsovereignty.identity.Palette;
import com.swishhyy.artificialsovereignty.network.AppearancePayload;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Keeps managed villagers' name tags in line with their kingdom identity and tells tracking clients
 * each one's kingdom, role and colors. Runs on the server thread; unloaded villagers are skipped, never forgotten.
 */
public final class AppearanceSync {
    /** How often names and appearance are reconciled with kingdom state. */
    public static final int REFRESH_TICKS = 40;

    private record Look(String kingdom, AppearanceRole role, int primary, int secondary, String name, Outfit outfit) {
        AppearancePayload payload(UUID entity) {
            return new AppearancePayload(entity, kingdom, role.ordinal(), primary, secondary);
        }

        AppearanceDetailPayload detail(UUID entity) {
            return new AppearanceDetailPayload(entity, outfit.ordinal());
        }
    }

    private final Supplier<Map<String, KingdomState>> kingdoms;
    private final BiFunction<MinecraftServer, String, Villager> loadedVillager;
    /** Desired look of every managed villager as of the last refresh, loaded or not. */
    private Map<UUID, Look> desired = new HashMap<>();
    /** Look last broadcast for each loaded villager. */
    private final Map<UUID, Look> broadcast = new HashMap<>();
    private final TerritoryNotices territory = new TerritoryNotices();

    public AppearanceSync(Supplier<Map<String, KingdomState>> kingdoms, BiFunction<MinecraftServer, String, Villager> loadedVillager) {
        this.kingdoms = kingdoms;
        this.loadedVillager = loadedVillager;
    }

    /** Sends the look of a managed villager to a player who just started tracking it (including on join). */
    public void startTracking(Entity entity, ServerPlayer player) {
        Look look = desired.get(entity.getUUID());
        if (look == null) return;
        if (ServerPlayNetworking.canSend(player, AppearancePayload.TYPE)) ServerPlayNetworking.send(player, look.payload(entity.getUUID()));
        if (ServerPlayNetworking.canSend(player, AppearanceDetailPayload.TYPE)) ServerPlayNetworking.send(player, look.detail(entity.getUUID()));
    }

    public void tick(MinecraftServer server) {
        if (server.getTickCount() % REFRESH_TICKS != 0) return;
        territory.tick(server, kingdoms.get());
        Map<UUID, Look> next = describeAll();
        for (var entry : next.entrySet()) {
            Villager villager = loadedVillager.apply(server, entry.getKey().toString());
            if (villager == null) {
                broadcast.remove(entry.getKey());
                continue;
            }
            Look look = entry.getValue();
            if (villager.getCustomName() == null || !look.name().equals(villager.getCustomName().getString()))
                villager.setCustomName(Component.literal(look.name()));
            if (!look.equals(broadcast.put(entry.getKey(), look))) send(villager, look.payload(entry.getKey()), look.detail(entry.getKey()));
        }
        for (UUID gone : java.util.List.copyOf(broadcast.keySet())) {
            if (next.containsKey(gone)) continue;
            broadcast.remove(gone);
            Villager villager = loadedVillager.apply(server, gone.toString());
            if (villager != null) send(villager, new AppearancePayload(gone, "", AppearanceRole.NONE.ordinal(), Palette.NO_COLOR, Palette.NO_COLOR), null);
        }
        desired = next;
    }

    public void clear() {
        desired = new HashMap<>();
        broadcast.clear();
        territory.clear();
    }

    private Map<UUID, Look> describeAll() {
        Map<UUID, Look> looks = new HashMap<>();
        for (var entry : kingdoms.get().entrySet()) {
            KingdomState state = entry.getValue();
            if (state.collapsed) continue;
            KingdomIdentity identity = state.identity;
            int primary = identity == null ? Palette.NO_COLOR : identity.primaryRgb();
            int secondary = identity == null ? Palette.NO_COLOR : identity.secondaryRgb();
            String kingId = entry.getKey();
            if (state.kingUuid != null && !state.successionPending)
                looks.put(UUID.fromString(state.kingUuid), new Look(kingId, AppearanceRole.ROYAL, primary, secondary,
                    NameTags.king(kingId, identity, state.generation, KingNames.of(state)), Outfit.PLAIN));
            for (CitizenState citizen : state.workers)
                looks.put(UUID.fromString(citizen.uuid), new Look(kingId, AppearanceRole.of(false, citizen.title), primary, secondary,
                    NameTags.citizen(kingId, identity, citizen.title, citizen.uuid, citizen.givenName), Outfit.of(citizen.title)));
        }
        return looks;
    }

    /** Detail may be null when the villager is no longer managed; the client then drops both records. */
    private static void send(Villager villager, AppearancePayload payload, AppearanceDetailPayload detail) {
        for (ServerPlayer player : PlayerLookup.tracking(villager)) {
            if (ServerPlayNetworking.canSend(player, AppearancePayload.TYPE)) ServerPlayNetworking.send(player, payload);
            if (detail != null && ServerPlayNetworking.canSend(player, AppearanceDetailPayload.TYPE)) ServerPlayNetworking.send(player, detail);
        }
    }
}
