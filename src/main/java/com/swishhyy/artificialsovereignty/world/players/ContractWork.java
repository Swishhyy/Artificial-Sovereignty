package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.players.ContractKind;
import com.swishhyy.artificialsovereignty.players.ContractProgress;
import com.swishhyy.artificialsovereignty.players.Exchange;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Tracked contracts: players accept them, the server verifies the work (presence sampled every few
 * seconds, places reached, kills witnessed by the death event, projects completed) and players claim
 * the reward in person from the King's real inventory.
 */
public final class ContractWork {
    public static final int SAMPLE_TICKS = ContractKind.PRESENCE_STEP_SECONDS * 20;
    private final KingdomHost host;

    public ContractWork(KingdomHost host) {
        this.host = host;
    }

    public String accept(ServerPlayer player, KingdomState state, String id, long day) {
        Contract contract = open(player, state, id, day);
        if (!contract.type().tracked()) return "Contract " + id + " is a delivery: bring the items with \"deliver " + id + "\".";
        if (state.government.hostileToPlayer(player.getName().getString(), player.getUUID().toString()))
            throw new IllegalArgumentException("This kingdom is hostile to you and offers you no work.");
        if (contract.type() == ContractKind.BUILD) {
            ConstructionProject project = state.construction().projects.get(contract.target());
            if (project == null || project.complete) throw new IllegalArgumentException("Project " + contract.target() + " needs no more help.");
        }
        state.relations().players().contracts.engage(id, player.getUUID().toString());
        return "Accepted contract " + id + ": " + contract.task() + ". Then claim " + contract.reward() + " beside the King with \"claim " + id + "\".";
    }

    public String abandon(ServerPlayer player, KingdomState state, String id) {
        state.relations().players().contracts.abandon(id, player.getUUID().toString());
        return "Abandoned contract " + id + "; its progress is lost.";
    }

    /** Pays the reward when the verified work is done and the King, standing beside the player, holds it. */
    public String claim(MinecraftServer server, ServerPlayer player, String kingId, KingdomState state, String id, long day) {
        Contract contract = open(player, state, id, day);
        String uuid = player.getUUID().toString();
        ContractProgress progress = state.relations().players().contracts;
        if (!progress.engaged(id, uuid)) throw new IllegalArgumentException("Accept contract " + id + " first.");
        if (progress.of(id, uuid) < contract.required())
            throw new IllegalArgumentException("Contract " + id + " is not done yet: " + progress.of(id, uuid) + "/" + contract.required() + ".");
        if (contract.type() == ContractKind.BUILD) {
            ConstructionProject project = state.construction().projects.get(contract.target());
            if (project == null || !project.complete) throw new IllegalArgumentException("Project " + contract.target() + " is not complete yet.");
        }
        Villager king = host.king(server, state);
        if (!PlayerContact.nearKing(player, king)) throw new IllegalArgumentException("Approach the King (within 4 blocks) to claim.");
        if (state.government.hostileToPlayer(player.getName().getString(), uuid))
            throw new IllegalArgumentException("This kingdom is hostile to you and pays you nothing.");
        Exchange payment = new Exchange(Map.of(), contract.reward());
        if (!payment.kingShortfall(item -> InventoryExchange.count(king.getInventory(), item)).isEmpty())
            throw new IllegalArgumentException("The King cannot pay this reward right now; try again later.");
        if (!InventoryExchange.execute(player.getInventory(), king.getInventory(), payment))
            throw new IllegalArgumentException("You have no room for the reward; nothing was paid.");
        Contract completed = state.contracts().complete(id, day);
        progress.completed(id, uuid, contract.type().repeatable());
        PlayerContact.note(state, player, day, "contract_fulfilled", id + " " + contract.type().id());
        host.event(server, kingId, "contract", player.getName().getString() + " fulfilled " + contract.type().id() + " contract " + id
            + " and received " + contract.reward() + "; completions " + completed.completions());
        return "Contract " + id + " fulfilled. Received " + contract.reward() + ".";
    }

    /** Samples presence-based work of every online, engaged player. */
    public void sample(MinecraftServer server) {
        for (var entry : host.kingdoms().entrySet()) {
            KingdomState state = host.standing(entry.getKey());
            if (state == null || state.contracts == null) continue;
            long day = host.day(server);
            ContractProgress progress = state.relations().players().contracts;
            progress.retain(id -> state.contracts.open(id, day) != null);
            for (Contract contract : state.contracts.open(day)) {
                if (contract.type() == ContractKind.DELIVER || contract.type() == ContractKind.BOUNTY) continue;
                for (var worker : progress.workers(contract.id()).entrySet()) {
                    if (worker.getValue() >= contract.required()) continue;
                    ServerPlayer player = PlayerContact.online(server, worker.getKey());
                    if (player == null || player.isSpectator() || !working(server, state, contract, player)) continue;
                    progress.add(contract.id(), worker.getKey(), 1, contract.required());
                    if (progress.of(contract.id(), worker.getKey()) >= contract.required())
                        PlayerContact.tell(player, "[" + entry.getKey() + "] Contract " + contract.id() + " work done; claim it beside the King with \"@"
                            + entry.getKey() + " claim " + contract.id() + "\".");
                }
            }
        }
    }

    /** Credits a kill to the killer's engaged bounty contracts whose target it matches under today's rules. */
    public void kill(MinecraftServer server, ServerPlayer killer, LivingEntity victim) {
        long day = host.day(server);
        String killerUuid = killer.getUUID().toString();
        for (String id : host.kingdoms().keySet()) {
            KingdomState state = host.standing(id);
            if (state == null || state.contracts == null) continue;
            ContractProgress progress = state.relations().players().contracts;
            for (Contract contract : state.contracts.open(day)) {
                if (contract.type() != ContractKind.BOUNTY || !progress.engaged(contract.id(), killerUuid)
                    || !matches(state, contract.target(), killer, victim)) continue;
                progress.add(contract.id(), killerUuid, 1, contract.required());
                PlayerContact.tell(killer, "[" + id + "] Bounty " + contract.id() + ": " + progress.of(contract.id(), killerUuid) + "/" + contract.required() + ".");
            }
        }
    }

    private boolean matches(KingdomState state, String target, ServerPlayer killer, LivingEntity victim) {
        if ((target.startsWith("player:") || target.startsWith("king:")) && protectedArea(victim)) return false;
        if (target.startsWith("player:")) {
            return victim instanceof ServerPlayer prey && prey != killer && prey.getName().getString().equalsIgnoreCase(target.substring(7))
                && host.configuration().rules().allowPlayerHostility()
                && state.government.hostileToPlayer(prey.getName().getString(), prey.getUUID().toString());
        }
        if (target.startsWith("king:")) {
            String enemy = target.substring(5);
            return victim instanceof Villager villager && enemy.equals(host.kingdomOf(villager)) && host.configuration().rules().allowKingWarfare()
                && state.military != null && state.military.wars.containsKey(enemy);
        }
        return BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString().equals(target);
    }

    private boolean protectedArea(LivingEntity victim) {
        String dimension = dimension((ServerLevel) victim.level());
        return host.configuration().world().protectedAreas().stream().anyMatch(area -> area.dimension().equals(dimension)
            && Government.contains(area.x(), area.z(), victim.getBlockX(), victim.getBlockZ(), area.radius()));
    }

    private boolean working(MinecraftServer server, KingdomState state, Contract contract, ServerPlayer player) {
        ServerLevel level = player.level();
        BlockPos at = player.blockPosition();
        int radius = contract.type().radius(contract.radius());
        boolean home = dimension(level).equals(state.kingDimension);
        return switch (contract.type()) {
            case SERVE -> "claim".equals(contract.target()) ? host.inClaim(state, level, at) : home && near(at, point(contract.target()), radius);
            case ESCORT -> {
                Villager citizen = host.villager(server, contract.target());
                yield citizen != null && citizen.isAlive() && citizen.level() == level && player.distanceTo(citizen) <= radius;
            }
            case EXPLORE -> {
                int[] place = point(contract.target());
                yield home && horizontal(at, place[0], place[1]) <= radius;
            }
            case BUILD -> {
                ConstructionProject project = state.construction().projects.get(contract.target());
                yield project != null && !project.complete && dimension(level).equals(project.dimension)
                    && near(at, new int[] {project.x, project.y, project.z}, ContractKind.BUILD_SITE_RADIUS);
            }
            case DELIVER, BOUNTY -> false;
        };
    }

    private Contract open(ServerPlayer player, KingdomState state, String id, long day) {
        if (!PlayerSettings.active().allowContracts()) throw new IllegalArgumentException("Contracts are disabled on this server.");
        if (state.relations().foreign().sanctionsPlayer(player.getName().getString(), player.getUUID().toString()))
            throw new IllegalArgumentException("This kingdom sanctions you: no contracts.");
        Contract contract = state.contracts == null ? null : state.contracts.open(id, day);
        if (contract == null) throw new IllegalArgumentException("No open contract " + id + ". See /kingdom screen or /kingdom info.");
        return contract;
    }

    private static int[] point(String target) {
        String[] parts = target.split(",");
        int[] values = new int[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = Integer.parseInt(parts[i]);
        return values;
    }

    private static boolean near(BlockPos at, int[] point, int radius) {
        return point.length == 3 && at.distSqr(new BlockPos(point[0], point[1], point[2])) <= (double) radius * radius;
    }

    private static double horizontal(BlockPos at, int x, int z) {
        return Math.hypot(at.getX() - x, at.getZ() - z);
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }
}
