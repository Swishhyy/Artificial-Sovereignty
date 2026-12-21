package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Spawns Kings on valid ground away from other kingdoms and founds their claims, either at once or
 * after a bounded scouting period in which the King may choose a site with the "settle" field.
 * Runs on the server thread.
 */
public final class KingFounding {
    /** What founding needs from the running game. */
    public interface Host {
        ModConfiguration config();
        Map<String, KingdomState> kingdoms();
        /** The kingdom's normal edit rule (claim, world edits, protected areas, other claims). */
        boolean mayEdit(KingdomState state, ServerLevel level, BlockPos pos);
        void registerKing(UUID uuid, String kingId);
        void event(MinecraftServer server, String kingId, String category, String summary);
        void save();
    }

    /** Extra margin kept beyond another kingdom's claim radius, as before separation was configurable. */
    static final int CLAIM_MARGIN = 40;
    /** Extra margin kept beyond a protected area's radius. */
    static final int PROTECTED_MARGIN = 32;
    static final int INITIAL_CLAIM_RADIUS = 32;
    static final long TICKS_PER_DAY = 24000L;
    /** Ticks between surveys of the spot a scouting King stands on. */
    static final int SURVEY_INTERVAL_TICKS = 100;
    static final int FIRST_REVIEW_DELAY_TICKS = 100;
    static final int STARTING_RECRUIT_ATTEMPTS = 10;
    static final int REVIEW_SOON_TICKS = 40;

    private final Host host;
    /** Why each King could not be placed most recently; for status, not saved. */
    private final Map<String, String> blocked = new HashMap<>();

    public KingFounding(Host host) {
        this.host = host;
    }

    public void clear() {
        blocked.clear();
    }

    /** Where every other living kingdom is, or will be founded by default if it is still scouting. */
    public static List<Separation.Site> otherSites(String kingId, Map<String, KingdomState> kingdoms) {
        List<Separation.Site> sites = new ArrayList<>();
        for (var entry : kingdoms.entrySet()) {
            KingdomState other = entry.getValue();
            if (entry.getKey().equals(kingId) || other.collapsed) continue;
            if (other.claimEstablished) sites.add(new Separation.Site(entry.getKey(), other.kingDimension, other.centerX, other.centerZ,
                other.government.radius + CLAIM_MARGIN));
            else if (other.scouting()) sites.add(new Separation.Site(entry.getKey(), other.settlement.originDimension,
                other.settlement.originX, other.settlement.originZ));
        }
        return sites;
    }

    /** Spawns the King at column (x, z) if the site is valid; false (with the reason kept for status) otherwise. */
    public boolean spawn(MinecraftServer server, ModConfiguration.King settings, KingdomState state, ServerLevel level, int x, int z) {
        if (!level.hasChunkAt(new BlockPos(x, 0, z))) return false;
        BlockPos pos = SpawnGround.find(level, x, z);
        if (pos == null) return block(settings.id(), level.dimensionType().hasCeiling()
            ? "kingdoms are not founded in dimensions with a ceiling (" + dimension(level) + ")" : "no valid standing ground at " + x + "," + z);
        String problem = siteProblem(settings.id(), state, dimension(level), x, z);
        if (problem != null) return block(settings.id(), problem);
        Entity spawned = com.swishhyy.artificialsovereignty.entity.ModEntities.CITIZEN.spawn(level, pos, EntitySpawnReason.COMMAND);
        if (!(spawned instanceof Citizen villager)) return block(settings.id(), "the villager could not be spawned");
        blocked.remove(settings.id());
        villager.addTag("artificial_sovereignty_king");
        villager.addTag("as_" + settings.id());
        // A new sovereign starts with its own default name; a King-given name belonged to the previous one.
        if (!villager.getUUID().toString().equals(state.kingBehavior.uuid)) state.kingBehavior.givenName = null;
        villager.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.king(settings.id(), state, state.generation,
            com.swishhyy.artificialsovereignty.identity.PersonalNames.of(villager.getUUID().toString(), state.kingBehavior.givenName)));
        villager.setCustomNameVisible(true);
        villager.setPersistenceRequired();
        PhysicalInventory.put(villager.getInventory(), Items.BREAD,
            Math.min(settings.startingBread(), PhysicalInventory.capacity(villager.getInventory(), Items.BREAD)));
        for (var supply : settings.startingItems().entrySet()) {
            var itemId = supply.getKey().contains(":") ? Identifier.parse(supply.getKey()) : Identifier.withDefaultNamespace(supply.getKey());
            var item = BuiltInRegistries.ITEM.getValue(itemId);
            if (item == null || item == Items.AIR) continue;
            PhysicalInventory.put(villager.getInventory(), item, Math.min(supply.getValue(), PhysicalInventory.capacity(villager.getInventory(), item)));
        }
        int banners = settings.startingItems().getOrDefault(com.swishhyy.artificialsovereignty.identity.KingdomBanner.STARTING_ITEM,
            com.swishhyy.artificialsovereignty.identity.KingdomBanner.DEFAULT_COUNT);
        if (banners > 0) com.swishhyy.artificialsovereignty.world.identity.KingdomBanners.give(level, villager.getInventory(),
            com.swishhyy.artificialsovereignty.identity.KingdomBanner.of(settings.id(), state.identity), banners);
        state.kingUuid = villager.getUUID().toString();
        host.registerKing(villager.getUUID(), settings.id());
        state.kingBehavior.uuid = state.kingUuid;
        state.kingDimension = dimension(level);
        // Recorded now: a King whose chunk unloads before the next refresh must still be found and reloaded.
        state.kingSeen = new com.swishhyy.artificialsovereignty.world.loading.LastSeen(dimension(level), pos.getX(), pos.getZ());
        com.swishhyy.artificialsovereignty.world.loading.KingdomChunks.keep(level, pos.getX(), pos.getZ(),
            com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.active().bodyChunks());
        // Code that reads the center without checking the claim sees the spawn point, as before scouting existed.
        state.centerX = x;
        state.centerZ = z;
        state.lastUpkeepDay = level.getGameTime() / TICKS_PER_DAY;
        state.kingBehavior.lastUpkeepDay = state.lastUpkeepDay;
        state.nextReviewTick = server.getTickCount() + FIRST_REVIEW_DELAY_TICKS;
        host.event(server, settings.id(), "spawn", "King entered the world at " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
        int scoutingDays = SettlementSettings.active().scoutingDays();
        // Only a new kingdom scouts; a King respawned for a kingdom with a claim or citizens refounds at once, as before.
        if (scoutingDays > 0 && !state.claimEstablished && state.workers.isEmpty()) {
            state.claimEstablished = false;
            state.settlement = SettlementRecord.scouting(dimension(level), x, z, server.overworld().getGameTime() + scoutingDays * TICKS_PER_DAY);
            host.event(server, settings.id(), "scouting", "Scouting for a settlement site within "
                + SettlementSettings.active().scoutRadius() + " blocks for up to " + scoutingDays + " day(s)");
            host.save();
        } else {
            found(server, settings, state, level, pos, "spawn point");
            state.nextReviewTick = server.getTickCount() + FIRST_REVIEW_DELAY_TICKS;
        }
        return true;
    }

    /** One kingdom pass for a loaded King whose claim is not founded: scouting, a chosen site, or the deadline. */
    public void tickUnfounded(MinecraftServer server, ModConfiguration.King settings, KingdomState state, Citizen king) {
        ServerLevel level = (ServerLevel) king.level();
        if (!state.scouting()) {
            // Saves from before scouting: found where the King stands, as the game always did.
            state.centerX = king.blockPosition().getX();
            state.centerZ = king.blockPosition().getZ();
            state.kingDimension = dimension(level);
            state.claimEstablished = true;
            return;
        }
        SettlementRecord record = state.settlement;
        long gameTime = server.overworld().getGameTime();
        if (record.hasOrder() && foundAtOrder(server, settings, state, king, record)) return;
        if (record.expired(gameTime)) {
            foundByDefault(server, settings, state, king, record);
            return;
        }
        BlockPos here = king.blockPosition();
        if (server.getTickCount() % SURVEY_INTERVAL_TICKS == 0 && dimension(level).equals(record.originDimension)
            && record.unsurveyed(here.getX(), here.getZ())) {
            record.note(SiteSurvey.survey(level, here, Separation.problem(record.originDimension, here.getX(), here.getZ(),
                otherSites(settings.id(), host.kingdoms()), SettlementSettings.active().minKingdomSeparation()), gameTime / TICKS_PER_DAY));
        }
    }

    /** Founds at the chosen site once the King stands near it; a site found unusable there is dropped with an event. */
    private boolean foundAtOrder(MinecraftServer server, ModConfiguration.King settings, KingdomState state, Citizen king, SettlementRecord record) {
        ServerLevel level = (ServerLevel) king.level();
        int x = record.orderX, z = record.orderZ;
        if (!dimension(level).equals(record.originDimension)
            || Math.hypot(king.blockPosition().getX() - x, king.blockPosition().getZ() - z) > SettlementRecord.SETTLE_REACH) return false;
        BlockPos pos = SpawnGround.find(level, x, z);
        String problem = pos == null ? "no valid standing ground at " + x + "," + z : siteProblem(settings.id(), state, record.originDimension, x, z);
        if (problem != null) {
            record.clearOrder();
            host.event(server, settings.id(), "settle_failed", "Cannot found the claim at " + x + "," + z + ": " + problem);
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + REVIEW_SOON_TICKS);
            return false;
        }
        found(server, settings, state, level, pos, "chosen site");
        return true;
    }

    /** Scouting ended without a usable choice: found where the King stands if valid, else at its spawn point. */
    private void foundByDefault(MinecraftServer server, ModConfiguration.King settings, KingdomState state, Citizen king, SettlementRecord record) {
        ServerLevel level = (ServerLevel) king.level();
        BlockPos here = king.blockPosition();
        if (dimension(level).equals(record.originDimension)
            && record.withinRadius(here.getX(), here.getZ(), SettlementSettings.active().scoutRadius())) {
            BlockPos ground = SpawnGround.find(level, here.getX(), here.getZ());
            if (ground != null && siteProblem(settings.id(), state, record.originDimension, here.getX(), here.getZ()) == null) {
                found(server, settings, state, level, ground, "scouting ended where the King stood");
                return;
            }
        }
        // The spawn point was valid when the King spawned there; starter beds are placed only if it is loaded and editable.
        ServerLevel origin = level;
        for (ServerLevel candidate : server.getAllLevels()) if (dimension(candidate).equals(record.originDimension)) origin = candidate;
        BlockPos ground = SpawnGround.find(origin, record.originX, record.originZ);
        found(server, settings, state, origin, ground != null ? ground : new BlockPos(record.originX, here.getY(), record.originZ),
            "scouting ended; spawn point");
    }

    private void found(MinecraftServer server, ModConfiguration.King settings, KingdomState state, ServerLevel level, BlockPos pos, String how) {
        state.kingDimension = dimension(level);
        state.centerX = pos.getX();
        state.centerZ = pos.getZ();
        state.claimEstablished = true;
        state.government.radius = Math.min(INITIAL_CLAIM_RADIUS, host.config().world().maxClaimRadius());
        if (state.settlement != null) state.settlement.settled();
        host.event(server, settings.id(), "founding", "Claim founded at " + pos.getX() + "," + pos.getZ() + " " + state.kingDimension + " (" + how + ")");
        if (settings.starterBeds() > 0) {
            int placed = starterBeds(level, state, pos, settings.starterBeds());
            if (placed < settings.starterBeds())
                host.event(server, settings.id(), "founding", "Placed " + placed + " of " + settings.starterBeds()
                    + " starter beds: no more flat, open, claimable ground within " + STARTER_BED_SEARCH_RADIUS + " blocks");
            BlockPos chest = starterChest(level, state, pos);
            host.event(server, settings.id(), "founding", chest == null ? "No room for a starter chest near the founding point."
                : "Placed a starter chest at " + chest.toShortString() + ", registered as storage " + String.join(", ", STARTER_STORAGE_NAMES) + ".");
        }
        state.startingRecruitRemaining = settings.startingVillagers() - 1;
        state.startingRecruitAttempts = STARTING_RECRUIT_ATTEMPTS;
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + REVIEW_SOON_TICKS);
        host.save();
    }

    /** Why column (x, z) is too close to another kingdom or a protected area, or null. */
    private String siteProblem(String kingId, KingdomState state, String dimension, int x, int z) {
        for (var entry : host.kingdoms().entrySet()) {
            KingdomState other = entry.getValue();
            if (other != state && other.claimEstablished && !other.collapsed && other.kingDimension.equals(dimension)
                && Government.contains(other.centerX, other.centerZ, x, z, other.government.radius + CLAIM_MARGIN))
                return "inside or beside the claim of " + entry.getKey();
        }
        for (var area : host.config().world().protectedAreas())
            if (area.dimension().equals(dimension) && Government.contains(area.x(), area.z(), x, z, area.radius() + PROTECTED_MARGIN))
                return "inside or beside a protected area";
        String crowded = Separation.problem(dimension, x, z, otherSites(kingId, host.kingdoms()), SettlementSettings.active().minKingdomSeparation());
        return crowded == null ? null : "too close to another kingdom: " + crowded;
    }

    /** Keeps the reason for status; candidate sites arrive with every generated chunk, so only debug logging. */
    private boolean block(String kingId, String reason) {
        if (!reason.equals(blocked.put(kingId, reason))) ArtificialSovereignty.LOGGER.debug("King {} not placed yet: {}", kingId, reason);
        return false;
    }

    /** Status suffix: scouting progress, or why an unspawned King has not been placed yet. */
    public String status(String kingId, KingdomState state) {
        if (state.scouting()) {
            var record = state.settlement;
            return " scouting from " + record.originX + "," + record.originZ + " (" + (record.candidates == null ? 0 : record.candidates.size())
                + " sites surveyed" + (record.hasOrder() ? ", chose " + record.orderX + "," + record.orderZ : "")
                + ", founds by day " + record.deadline / TICKS_PER_DAY + ")";
        }
        String reason = state.kingUuid == null && !state.collapsed ? blocked.get(kingId) : null;
        return reason == null ? "" : " (last site rejected: " + reason + ")";
    }

    // Optional administrator-granted starter infrastructure, never a model-created free resource.
    /** Rings searched around the founding point for flat, open ground for each starter bed and its torch. */
    private static final int STARTER_BED_SEARCH_RADIUS = 10;
    private static final int STARTER_BED_SEARCH_HEIGHT = 4;

    /**
     * Places starter beds in a row south-east of the founding point, then on the nearest other valid ground for any
     * that did not fit; returns how many it placed.
     */
    /** One real chest, registered as "stores", the storage the starter library's jobs use, so they work from day one. */
    static final List<String> STARTER_STORAGE_NAMES = List.of("stores");

    private BlockPos starterChest(ServerLevel level, KingdomState state, BlockPos origin) {
        for (int radius = 2; radius <= STARTER_BED_SEARCH_RADIUS; radius++)
            for (int dx = -radius; dx <= radius; dx++)
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = -4; dy <= 4; dy++) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (!level.hasChunkAt(pos) || !host.mayEdit(state, level, pos) || !SpawnGround.roomForBody(level, pos)
                            || !SpawnGround.roomForBody(level, pos.above()) || !level.getBlockState(pos.below()).isSolid()
                            || level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES)) continue;
                        if (!level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3)) continue;
                        for (String name : STARTER_STORAGE_NAMES)
                            state.construction().storage().register(name, pos.getX(), pos.getY(), pos.getZ(), state.kingDimension, null);
                        return pos;
                    }
                }
        return null;
    }

    private int starterBeds(ServerLevel level, KingdomState state, BlockPos origin, int count) {
        int placed = 0;
        for (int i = 0; i < count; i++)
            if (placeStarterBed(level, state, origin.offset(3 + (i % 4) * 2, 0, 3 + (i / 4) * 3))) placed++;
        for (int radius = 2; radius <= STARTER_BED_SEARCH_RADIUS && placed < count; radius++)
            for (int dx = -radius; dx <= radius && placed < count; dx++)
                for (int dz = -radius; dz <= radius && placed < count; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = -STARTER_BED_SEARCH_HEIGHT; dy <= STARTER_BED_SEARCH_HEIGHT; dy++)
                        if (placeStarterBed(level, state, origin.offset(dx, dy, dz))) {
                            placed++;
                            break;
                        }
                }
        return placed;
    }

    private boolean placeStarterBed(ServerLevel level, KingdomState state, BlockPos foot) {
        BlockPos head = foot.north();
        BlockPos light = foot.south();
        for (BlockPos pos : List.of(foot, head, light))
            if (!host.mayEdit(state, level, pos) || !level.hasChunkAt(pos) || !SpawnGround.roomForBody(level, pos)
                || !level.getBlockState(pos.below()).isSolid()) return false;
        var bed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("white_bed")).defaultBlockState()
            .setValue(BedBlock.FACING, Direction.NORTH);
        if (com.swishhyy.artificialsovereignty.world.housing.Footing.problem(level, foot, bed, head) != null
            || com.swishhyy.artificialsovereignty.world.housing.Footing.problem(level, light, Blocks.TORCH.defaultBlockState(), null) != null) return false;
        // A citizen spawns standing on the bed, so the two blocks above it must be clear too (low leaves suffocate).
        for (BlockPos pos : List.of(foot.above(), foot.above(2), head.above(), head.above(2)))
            if (!level.hasChunkAt(pos) || !SpawnGround.roomForBody(level, pos)) return false;
        level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), 2);
        level.setBlock(head, bed.setValue(BedBlock.PART, BedPart.HEAD), 3);
        level.setBlock(light, Blocks.TORCH.defaultBlockState(), 3);
        return true;
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }
}
