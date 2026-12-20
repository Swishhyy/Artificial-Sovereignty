package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.Visit;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.logistics.StorageAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;

/**
 * Block interactions inside claims: using a block item is a "block_place" event, opening a container a
 * "container_open" event, and items missing from that container when the player closes it an
 * "item_taken" event. Registered storage the King declared public is exempt. Interactions are never cancelled.
 */
final class InteractionWatch {
    private record Opened(String kingId, ServerLevel level, BlockPos pos, Map<String, Integer> counts) {}

    private final CivicWorld world;
    private final LawEnforcement laws;
    private final Function<String, Visit> visits;
    private final Map<UUID, Opened> opened = new HashMap<>();

    InteractionWatch(CivicWorld world, LawEnforcement laws, Function<String, Visit> visits) {
        this.world = world;
        this.laws = laws;
        this.visits = visits;
    }

    void onUseBlock(ServerPlayer player, ServerLevel level, InteractionHand hand, BlockHitResult hit) {
        if (player.isSpectator()) return;
        BlockPos pos = hit.getBlockPos();
        MinecraftServer server = level.getServer();
        boolean holdsItem = !player.getItemInHand(hand).isEmpty();
        Container container = level.getBlockEntity(pos) instanceof Container found && !(player.isSecondaryUseActive() && holdsItem) ? found : null;
        boolean places = container == null && player.getItemInHand(hand).getItem() instanceof BlockItem;
        if (container == null && !places) return;
        for (var entry : world.kingdoms().entrySet()) {
            String id = entry.getKey();
            KingdomState state = entry.getValue();
            if (state.collapsed || !world.active(id) || !world.inClaim(state, level, pos)) continue;
            Visit visit = visits.apply(id + ":" + player.getUUID());
            if (container != null) {
                if (publicStorage(state, level, pos)) continue;
                opened.put(player.getUUID(), new Opened(id, level, pos.immutable(), StorageAccess.count(container)));
                if (visit.allow("container_open", server.getTickCount())) laws.enforce(server, id, state, player, "container_open", pos);
            } else if (visit.allow("block_place", server.getTickCount())) {
                laws.enforce(server, id, state, player, "block_place", pos.relative(hit.getDirection()));
            }
        }
    }

    /** Checks containers whose menu the player has closed since opening them. */
    void checkClosed(MinecraftServer server) {
        opened.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) return true;
            if (player.containerMenu != player.inventoryMenu) return false;
            taken(server, player, entry.getValue());
            return true;
        });
    }

    void forget(UUID player) {
        opened.remove(player);
    }

    void clear() {
        opened.clear();
    }

    private void taken(MinecraftServer server, ServerPlayer player, Opened opened) {
        KingdomState state = world.kingdoms().get(opened.kingId());
        if (state == null || state.collapsed || !opened.level().isLoaded(opened.pos())
            || !(opened.level().getBlockEntity(opened.pos()) instanceof Container container)) return;
        Map<String, Integer> after = StorageAccess.count(container);
        Map<String, Integer> missing = new TreeMap<>();
        opened.counts().forEach((item, before) -> {
            int lost = before - after.getOrDefault(item, 0);
            if (lost > 0) missing.put(item, lost);
        });
        if (missing.isEmpty() || !visits.apply(opened.kingId() + ":" + player.getUUID()).allow("item_taken", server.getTickCount())) return;
        Payments.note(server, state, player, "took_items", missing + " at " + opened.pos().toShortString());
        world.event(server, opened.kingId(), "territory_activity", player.getName().getString() + " took " + missing
            + " from a container at " + opened.pos().toShortString());
        laws.enforce(server, opened.kingId(), state, player, "item_taken", opened.pos());
    }

    private static boolean publicStorage(KingdomState state, ServerLevel level, BlockPos pos) {
        String dimension = level.dimension().identifier().toString();
        for (var site : state.construction().storage().sites.entrySet()) {
            StorageRegistry.StorageSite storage = site.getValue();
            if (storage.x == pos.getX() && storage.y == pos.getY() && storage.z == pos.getZ() && dimension.equals(storage.dimension))
                return "public".equals(state.government.polity().owner(site.getKey()));
        }
        return false;
    }
}
