package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.pathfinder.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Finds, rechecks and reassigns citizen beds, and paces citizens by fatigue and characteristics.
 * Runs on the server thread. Beds in unloaded chunks are never judged; only a definite failure
 * releases a bed. Losing a bed costs nothing beyond homelessness (and morale, when enabled).
 */
public final class Housing {
    /** Out-of-claim beds are path-checked only from a King this close and idle, so the probe never redirects it. */
    static final int PATH_CHECK_DISTANCE = 32;
    /** Each rehousing attempt scans the search box, so attempts per check are capped. */
    static final int MAX_REHOUSING_ATTEMPTS = 2;
    static final int MAX_LISTED_CONDITIONS = 12;
    /** SovereigntyGame runs kingdom logic once per second. */
    static final int KINGDOM_TICK_INTERVAL = 20;

    /** What the housing check needs from the game for one kingdom. */
    public interface KingdomAccess {
        boolean inClaim(ServerLevel level, BlockPos pos);

        /** Whether a citizen of this kingdom may be housed here (the recruitment rule: editable claim land). */
        boolean mayHouse(ServerLevel level, BlockPos pos);

        /** The loaded villager, or null when unloaded (never evidence of death). */
        Villager loaded(String uuid);

        void event(String category, String summary);
    }

    private HousingSettings settings;

    public Housing(HousingSettings settings) {
        this.settings = settings;
    }

    public void apply(HousingSettings updated) {
        settings = updated;
    }

    /** Whether a housing check falls in this kingdom tick; kingdoms tick every {@code KINGDOM_TICK_INTERVAL} ticks. */
    public boolean due(long tick) {
        return tick % settings.checkIntervalTicks() < KINGDOM_TICK_INTERVAL;
    }

    /** Beds already owned, when the rules give each citizen a dedicated bed; otherwise none. */
    public static BedReservations reservations(ModConfiguration.Rules rules, Iterable<KingdomState> kingdoms) {
        return rules.requireDedicatedBed() ? BedReservations.of(kingdoms) : BedReservations.none();
    }

    /** First free valid bed foot near {@code center} that {@code mayHouse} allows, or null. */
    public BlockPos findBed(ServerLevel level, BlockPos center, ModConfiguration.Rules rules,
                            BedReservations reservations, Predicate<BlockPos> mayHouse) {
        var view = new LevelBlockView(level);
        BedRequirements requirements = requirements(rules);
        String dimension = dimension(level);
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-BedRules.SEARCH_RADIUS, -BedRules.SEARCH_HEIGHT, -BedRules.SEARCH_RADIUS),
                center.offset(BedRules.SEARCH_RADIUS, BedRules.SEARCH_HEIGHT, BedRules.SEARCH_RADIUS))) {
            Cell foot = LevelBlockView.cell(probe);
            if (BedRules.head(view, foot) == null || reservations.reserved(dimension, probe.asLong())) continue;
            BlockPos pos = probe.immutable();
            if (mayHouse.test(pos) && BedRules.evaluate(view, foot, requirements, true) == null) return pos;
        }
        return null;
    }

    /**
     * The slow housing check for one kingdom: release beds that definitely fail the rules (one event
     * each), try to rehouse a few homeless loaded citizens nearby, and refresh the census.
     */
    public void check(MinecraftServer server, KingdomState state, ModConfiguration.Rules rules, Villager king,
                      Iterable<KingdomState> kingdoms, KingdomAccess access) {
        long day = day(server);
        HousingRecord record = state.housing();
        BedRequirements requirements = requirements(rules);
        BedReservations reservations = reservations(rules, kingdoms);
        for (CitizenState worker : state.workers) {
            if (worker.lastSleptDay < 0) worker.lastSleptDay = day;
            if (worker.bed == null) continue;
            BedProblem problem = recheck(server, worker, requirements, king, access);
            if (problem == null || !problem.definite()) continue;
            String lost = shortId(worker) + " lost the bed at " + describe(worker) + ": " + problem.reason();
            reservations.release(worker);
            record.problem(day, lost);
            if (worker.loyalty != null) CitizenTraits.remember(worker, day, "lost the bed: " + problem.reason());
            access.event("housing_lost", worker.uuid + " is homeless; " + lost);
        }
        int attempts = 0;
        for (CitizenState worker : state.workers) {
            if (worker.bed != null || attempts >= MAX_REHOUSING_ATTEMPTS) continue;
            Villager villager = access.loaded(worker.uuid);
            if (villager == null || !villager.isAlive()) continue;
            attempts++;
            ServerLevel level = (ServerLevel) villager.level();
            BlockPos bed = findBed(level, villager.blockPosition(), rules, reservations, pos -> access.mayHouse(level, pos));
            if (bed == null) continue;
            reservations.assign(worker, dimension(level), bed.asLong());
            access.event("housing_assigned", worker.uuid + " moved into the bed at " + bed.toShortString());
            if (worker.loyalty != null) CitizenTraits.remember(worker, day, "moved into the bed at " + bed.toShortString());
        }
        if (king != null) census(record, day, (ServerLevel) king.level(), king.blockPosition(), requirements, reservations,
            pos -> access.mayHouse((ServerLevel) king.level(), pos));
        int shortage = record.shortage(state.workers);
        if (shortage > 0 && record.housingRequestDay < day) {
            record.housingRequestDay = day;
            access.event("housing_request", shortage + " homeless citizens have no free valid bed near your King or themselves");
        }
        traits(state, record, day, access);
        record.conditions = conditions(state, day);
    }

    /** Daily loyalty and history, and death from old age of loaded citizens, when housing.json enables them. */
    private void traits(KingdomState state, HousingRecord record, long day, KingdomAccess access) {
        if (!settings.personalTraits() && settings.lifespanDays() == 0) return;
        boolean newDay = record.traitsDay >= 0 && record.traitsDay < day;
        record.traitsDay = day;
        List<Villager> aged = new ArrayList<>();
        for (CitizenState worker : state.workers) {
            CitizenTraits.initialise(worker, day, settings.personalTraits());
            if (newDay && settings.personalTraits()) {
                worker.loyalty = CitizenTraits.dailyLoyalty(worker.loyalty, worker.hungerDays > 0, worker.bed == null);
                if (worker.hungerDays > 0) CitizenTraits.remember(worker, day, "went hungry");
            }
            if (!CitizenTraits.oldAgeReached(worker, day, settings.lifespanDays())) continue;
            Villager villager = access.loaded(worker.uuid);
            if (villager != null && villager.isAlive()) aged.add(villager);
        }
        // Killing removes the citizen from the kingdom (death event), so it happens after the iteration.
        for (Villager villager : aged) {
            access.event("natural_death", villager.getStringUUID() + " died of old age");
            villager.kill((ServerLevel) villager.level());
        }
    }

    /** Behavior steps for one citizen tick; the King and citizens without these features keep the base budget. */
    public int steps(MinecraftServer server, KingdomState state, CitizenState citizen, int baseSteps, int maxSteps) {
        if (citizen == state.kingBehavior || (settings.fatigueDays() == 0 && !settings.characteristics() && !settings.personalTraits())) return baseSteps;
        int steps = WorkRate.steps(settings, baseSteps, maxSteps, daysAwake(citizen, day(server)), experience(citizen),
            citizen.hungerDays, citizen.bed == null);
        return settings.personalTraits() && CitizenTraits.disloyal(citizen) ? Math.max(1, steps / 2) : steps;
    }

    /** Counts one successful action toward the citizen's current template, when characteristics are on. */
    public void recordSuccess(KingdomState state, CitizenState citizen) {
        if (!settings.characteristics() || citizen == state.kingBehavior || citizen.template == null) return;
        citizen.experience = WorkRate.gain(citizen.experience, citizen.template);
    }

    private BedRequirements requirements(ModConfiguration.Rules rules) {
        return settings.requirements(rules.minimumBedLight(), rules.requireSafeBed());
    }

    private static BedProblem recheck(MinecraftServer server, CitizenState worker, BedRequirements requirements,
                                      Villager king, KingdomAccess access) {
        if (worker.bedDimension == null) return BedProblem.UNLOADED;
        ServerLevel level = null;
        for (ServerLevel candidate : server.getAllLevels()) if (dimension(candidate).equals(worker.bedDimension)) level = candidate;
        if (level == null) return BedProblem.WRONG_DIMENSION;
        long foot;
        try {
            foot = Long.parseLong(worker.bed.trim());
        } catch (NumberFormatException malformed) {
            return BedProblem.MISSING;
        }
        BlockPos pos = BlockPos.of(foot);
        // Occupancy is not rechecked: the owner sleeping, or a player resting briefly, is no reason to evict.
        BedProblem problem = BedRules.evaluate(new LevelBlockView(level), LevelBlockView.cell(pos), requirements, false);
        if (problem != null || !requirements.safety() || access.inClaim(level, pos)) return problem;
        if (king == null || king.level() != level || !king.getNavigation().isDone()
            || king.blockPosition().distManhattan(pos) > PATH_CHECK_DISTANCE) return BedProblem.UNLOADED;
        Path path = king.getNavigation().createPath(pos, 1);
        return path != null && path.canReach() ? null : BedProblem.UNREACHABLE;
    }

    private static void census(HousingRecord record, long day, ServerLevel level, BlockPos center, BedRequirements requirements,
                               BedReservations reservations, Predicate<BlockPos> mayHouse) {
        var view = new LevelBlockView(level);
        String dimension = dimension(level);
        int total = 0, free = 0, invalid = 0;
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-BedRules.SEARCH_RADIUS, -BedRules.SEARCH_HEIGHT, -BedRules.SEARCH_RADIUS),
                center.offset(BedRules.SEARCH_RADIUS, BedRules.SEARCH_HEIGHT, BedRules.SEARCH_RADIUS))) {
            Cell foot = LevelBlockView.cell(probe);
            if (BedRules.head(view, foot) == null) continue;
            total++;
            BedProblem problem = BedRules.evaluate(view, foot, requirements, true);
            if (problem == null) {
                if (!reservations.reserved(dimension, probe.asLong()) && mayHouse.test(probe.immutable())) free++;
            } else if (problem.definite() && problem != BedProblem.OCCUPIED) invalid++;
        }
        record.census(day, total, free, invalid);
    }

    private String conditions(KingdomState state, long day) {
        if (settings.fatigueDays() == 0 && !settings.characteristics() && !settings.personalTraits()) return "";
        StringBuilder text = new StringBuilder();
        int listed = 0;
        for (CitizenState worker : state.workers) {
            if (listed++ == MAX_LISTED_CONDITIONS) {
                text.append(state.workers.size() - MAX_LISTED_CONDITIONS).append(" more not listed");
                break;
            }
            text.append(shortId(worker));
            if (settings.fatigueDays() > 0) {
                long awake = daysAwake(worker, day);
                text.append(" awake ").append(awake).append("d").append(WorkRate.fatigued(settings, awake) ? " (fatigued)" : "");
            }
            if (settings.characteristics())
                text.append(" morale ").append(WorkRate.morale(settings, worker.hungerDays, worker.bed == null))
                    .append(" proficiency ").append(WorkRate.proficiencyPercent(settings, experience(worker))).append('%')
                    .append(worker.template == null ? "" : " at " + worker.template);
            if (settings.personalTraits()) text.append(CitizenTraits.describe(worker, day));
            text.append("; ");
        }
        if (settings.fatigueDays() > 0) text.append("completing the sleep primitive resets days awake");
        return text.toString();
    }

    private static long daysAwake(CitizenState citizen, long day) {
        return citizen.lastSleptDay < 0 ? 0 : Math.max(0, day - citizen.lastSleptDay);
    }

    private static int experience(CitizenState citizen) {
        return citizen.experience == null || citizen.template == null ? 0 : citizen.experience.getOrDefault(citizen.template, 0);
    }

    private static String describe(CitizenState worker) {
        try {
            return BlockPos.of(Long.parseLong(worker.bed.trim())).toShortString();
        } catch (NumberFormatException malformed) {
            return worker.bed;
        }
    }

    private static String shortId(CitizenState worker) {
        return worker.uuid == null || worker.uuid.length() < 8 ? String.valueOf(worker.uuid) : worker.uuid.substring(0, 8);
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
