package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Correspondence;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/** Applies validated strategic output on the server thread. */
final class DecisionExecutor {
    private static final Gson GSON = new Gson();
    private final SovereigntyGame game;

    DecisionExecutor(SovereigntyGame game) { this.game = game; }

    void apply(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                       String raw, ServerPlayer replyTo, java.util.List<String> sentInbox) {
        try {
            JsonObject response = KingDecision.parse(raw);
            if (response.has("offers")) {
                var offers = response.getAsJsonObject("offers");
                if (offers.size() > 12) throw new IllegalArgumentException("Too many offers");
                var validated = new java.util.LinkedHashMap<String, Barter>();
                for (var entry : offers.entrySet()) {
                    if (!entry.getKey().matches("[a-z0-9_-]{1,32}")) throw new IllegalArgumentException("Invalid offer ID");
                    Barter offer = GSON.fromJson(entry.getValue(), Barter.class);
                    offer.validate();
                    validated.put(entry.getKey(), offer);
                }
                state.offers = validated;
            }
            if (response.has("knowledge")) {
                StringBuilder notes = new StringBuilder();
                for (var query : response.getAsJsonArray("knowledge")) {
                    String term = query.getAsString();
                    if (term.startsWith("template:") || term.startsWith("blueprint:")) {
                        String id = term.substring(term.indexOf(':') + 1);
                        Object design = term.startsWith("template:") ? state.templates.get(id) : state.blueprints.get(id);
                        notes.append(term).append("=").append(GSON.toJson(design)).append('\n');
                        continue;
                    }
                    notes.append(term).append(": ").append(com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog.search(term));
                    String lower = term.toLowerCase(java.util.Locale.ROOT);
                    notes.append(" item IDs: ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet().stream()
                        .map(Object::toString).filter(id -> id.contains(lower)).limit(24).toList());
                    notes.append(" block IDs: ").append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().stream()
                        .map(Object::toString).filter(id -> id.contains(lower)).limit(24).toList()).append('\n');
                }
                state.knowledgeNotes = safe(notes.toString(), 5000);
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 200);
            }
            if (response.has("blueprint")) {
                Blueprint blueprint = GSON.fromJson(response.get("blueprint"), Blueprint.class);
                if (state.blueprints.size() >= 64 && !state.blueprints.containsKey(blueprint.id()))
                    throw new IllegalArgumentException("Blueprint limit reached");
                state.blueprints.put(blueprint.id(), blueprint);
            }
            if (game.configuration().rules().allowPlayerJoining() && !game.configuration().world().membershipMode().equals("deny") && response.has("membership")) {
                for (var entry : response.getAsJsonObject("membership").entrySet()) {
                    if (state.members.size() >= 128 && !state.members.containsKey(entry.getKey())) break;
                    if ("none".equals(entry.getValue().getAsString())) state.members.remove(entry.getKey());
                    else {
                        String status = entry.getValue().getAsString();
                        // A model can invite, but cannot enroll a player without their explicit join message.
                        if ("member".equals(status) && !"member".equals(state.members.get(entry.getKey()))) status = "invited";
                        state.members.put(entry.getKey(), status);
                    }
                }
            }
            if (response.has("objective") && response.get("objective").isJsonPrimitive())
                state.objective = safe(response.get("objective").getAsString(), 500);
            if (response.has("memory") && response.get("memory").isJsonPrimitive())
                state.memory = safe(response.get("memory").getAsString(), 2500);
            if (response.has("behavior") && response.get("behavior").isJsonObject()) {
                BehaviorMachine machine = BehaviorMachine.parse(response.get("behavior").toString());
                if (state.templates.size() >= 128 && !state.templates.containsKey(machine.id()))
                    throw new IllegalArgumentException("Template limit reached");
                BehaviorMachine previous = state.templates.put(machine.id(), machine);
                if (previous != null && !previous.equals(machine)) {
                    state.reports.computeIfAbsent(machine.id(), ignored -> new WorkReport()).revise();
                    for (CitizenState worker : state.workers)
                        if (machine.id().equals(worker.template)) worker.assign(machine.id());
                    if (machine.id().equals(state.kingBehavior.template)) state.kingBehavior.assign(machine.id());
                }
                boolean assignAll = response.has("assignAll")
                    && response.get("assignAll").getAsBoolean();
                if (assignAll) {
                    for (CitizenState worker : state.workers) {
                        worker.assign(machine.id());
                    }
                }
                game.appendEvent(server, settings.id(), "template", "King created behavior " + machine.id());
            }
            applyAssignments(server, settings, state, response);
            applyGovernment(state, response);
            if (response.has("diplomacy") && response.get("diplomacy").isJsonObject()) {
                for (var entry : response.getAsJsonObject("diplomacy").entrySet())
                    game.deliver(server, settings.id(), entry.getKey(), safe(entry.getValue().getAsString(), 300), game.kingEntity(server, state));
            }
            if (response.has("recruit") && response.get("recruit").getAsInt() > 0) {
                if (!game.recruit(server, settings.id())) {
                    game.appendEvent(server, settings.id(), "recruitment_failed",
                        "Recruitment requires bread, room under population cap and safe unclaimed bed.");
                } else if (response.has("recruitTemplate")) {
                    String template = response.get("recruitTemplate").getAsString();
                    if (state.templates.containsKey(template)) state.workers.getLast().assign(template);
                }
            }
            if (response.has("message") && response.get("message").isJsonPrimitive()) {
                String speech = safe(response.get("message").getAsString(), 200);
                if (!speech.isBlank()) {
                    if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                        "[King " + settings.id() + "] " + speech));
                    else game.broadcast(server, "[King " + settings.id() + "] " + speech);
                }
            }
            Correspondence.acknowledge(state.inbox, sentInbox);
            if (!state.inbox.isEmpty()) state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
            game.appendEvent(server, settings.id(), "decision", "Objective: " + safe(state.objective, 200));
            game.save();
        } catch (RuntimeException exception) {
            state.failedRequests++;
            state.nextReviewTick = server.getTickCount() + 1200;
            game.appendEvent(server, settings.id(), "decision_rejected", safe(exception.getMessage(), 200));
            ArtificialSovereignty.LOGGER.warn("Rejected King {} decision: {}", settings.id(),
                safe(exception.getMessage(), 300));
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                "King " + settings.id() + " produced an invalid decision; inspect server logs."));
        }
    }

    private void applyAssignments(MinecraftServer server, ModConfiguration.King settings, KingdomState state, JsonObject response) {
        if (response.has("kingBehavior")) {
            String template = response.get("kingBehavior").getAsString();
            if (state.templates.containsKey(template)) state.kingBehavior.assign(template);
        }
        if (response.has("assignments") && response.get("assignments").isJsonObject()) {
            var assignments = response.getAsJsonObject("assignments");
            for (var citizen : state.workers) if (assignments.has(citizen.uuid)) {
                String template = assignments.get(citizen.uuid).getAsString();
                if (state.templates.containsKey(template)) citizen.assign(template);
            }
        }
        if (response.has("titles") && response.get("titles").isJsonObject()) {
            var titles = response.getAsJsonObject("titles");
            for (var citizen : state.workers) if (titles.has(citizen.uuid)) {
                citizen.title = safe(titles.get(citizen.uuid).getAsString(), 40);
                Villager entity = game.villagerEntity(server, citizen.uuid);
                if (entity != null) entity.setCustomName(Component.literal("AS " + citizen.title + " [" + settings.id() + "] " + citizen.uuid.substring(0, 8)));
            }
        }
    }

    private void applyGovernment(KingdomState state, JsonObject response) {
        if (!response.has("government") || !response.get("government").isJsonObject()) return;
        JsonObject decision = response.getAsJsonObject("government");
        Government government = state.government;
        if (decision.has("name")) government.name = safe(decision.get("name").getAsString(), 80);
        if (decision.has("constitution")) government.constitution = safe(decision.get("constitution").getAsString(), 500);
        if (decision.has("radius")) government.radius = Math.max(8, Math.min(game.configuration().world().maxClaimRadius(), decision.get("radius").getAsInt()));
        if (decision.has("laws") && decision.get("laws").isJsonObject())
            for (var law : decision.getAsJsonObject("laws").entrySet()) government.setLaw(law.getKey(), law.getValue().getAsString());
        if (decision.has("relationships") && decision.get("relationships").isJsonObject())
            for (var relation : decision.getAsJsonObject("relationships").entrySet()) government.setRelationship(relation.getKey(), relation.getValue().getAsString());
        if (decision.has("taxBread")) government.taxBread = decision.get("taxBread").getAsInt();
        if (decision.has("enforcement")) {
            for (var rule : decision.getAsJsonObject("enforcement").entrySet())
                government.setEnforcement(rule.getKey(), GSON.fromJson(rule.getValue(), Government.Enforcement.class));
        }
        if (decision.has("offices") && decision.get("offices").isJsonObject()) {
            for (var office : decision.getAsJsonObject("offices").entrySet()) {
                if (government.offices.size() >= 32 && !government.offices.containsKey(office.getKey())) break;
                government.offices.put(safe(office.getKey(), 40), safe(office.getValue().getAsString(), 200));
            }
        }
    }

}
