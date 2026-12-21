package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.chat.MessageTone;
import com.swishhyy.artificialsovereignty.chat.RepeatGate;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.governance.GovernmentPlan;
import com.swishhyy.artificialsovereignty.governance.Correspondence;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandlers;
import com.swishhyy.artificialsovereignty.world.chat.KingdomChat;
import com.swishhyy.artificialsovereignty.world.integrity.KingdomSnapshot;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/** Applies validated strategic output on the server thread. */
final class DecisionExecutor {
    private static final Gson GSON = new Gson();
    private final SovereigntyGame game;

    /** A King repeating the same public line within this many ticks (five minutes) is kept out of chat. */
    private static final long REPEATED_SPEECH_TICKS = 6000;
    private final RepeatGate repeatedSpeech = new RepeatGate(REPEATED_SPEECH_TICKS);
    /** Least gap between a King's unprompted chat announcements; the rest are kept in the journal only. */
    private static final long ANNOUNCEMENT_GAP_TICKS = 2400;
    private final java.util.Map<String, Long> lastAnnouncement = new java.util.HashMap<>();

    DecisionExecutor(SovereigntyGame game) { this.game = game; }

    /** Why a decision was rejected; {@code beforeMutation} means only parsing/validation failed and nothing changed. */
    record Rejection(String reason, boolean beforeMutation) {}

    /** Returns null when the decision was applied. */
    Rejection apply(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                       String raw, ServerPlayer replyTo, java.util.List<String> sentInbox) {
        return apply(server, settings, state, raw, replyTo, sentInbox, false);
    }

    /**
     * Last resort for a decision that failed validation: applies it without the first top-level field whose removal
     * makes it valid, so one bad field (a malformed law, say) no longer throws away the plan, jobs and speech around
     * it. Returns the dropped field, or null when no single field explains the rejection. Costs no model call.
     */
    String salvage(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                   String raw, ServerPlayer replyTo, java.util.List<String> sentInbox) {
        JsonObject full;
        try {
            full = KingDecision.parse(raw);
        } catch (RuntimeException unreadable) {
            return null;
        }
        if (full.size() < 2) return null;
        for (String key : new java.util.ArrayList<>(full.keySet())) {
            JsonObject rest = full.deepCopy();
            rest.remove(key);
            Rejection rejection = apply(server, settings, state, rest.toString(), replyTo, sentInbox, true);
            if (rejection == null) {
                game.appendEvent(server, settings.id(), "decision_note", "Applied the rest of the decision without its invalid '"
                    + safe(key, 40) + "' field; send that field again, fixed, next time.");
                return key;
            }
            if (!rejection.beforeMutation()) return null;
        }
        return null;
    }

    /** {@code quiet} rejections (salvage attempts) leave no journal entry, counter or player notice. */
    private Rejection apply(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                            String raw, ServerPlayer replyTo, java.util.List<String> sentInbox, boolean quiet) {
        boolean validated = false;
        // Saved data of every kingdom before mutation; restored if anything fails before the commit point.
        KingdomSnapshot snapshot = null;
        boolean committed = false;
        try {
            JsonObject response = KingDecision.parse(raw);
            var government = GovernmentPlan.preview(state.government, response, game.configuration().world().maxClaimRadius(),
                server.overworld().getGameTime() / 24000L);
            BehaviorMachine machine = response.has("behavior") ? com.swishhyy.artificialsovereignty.world.behavior.TemplateComposition.prepare(
                state, BehaviorMachine.parse(response.get("behavior").toString())) : null;
            Blueprint blueprint = response.has("blueprint") ? GSON.fromJson(response.get("blueprint"), Blueprint.class) : null;
            if (blueprint != null && state.blueprints.size() >= 64 && !state.blueprints.containsKey(blueprint.id()))
                throw new IllegalArgumentException("blueprint: the kingdom already keeps 64 blueprints; reuse an existing id to replace one");
            java.util.Map<String, Barter> validatedOffers = null;
            if (response.has("offers")) {
                var offers = response.getAsJsonObject("offers");
                if (offers.size() > 12)
                    throw new IllegalArgumentException("offers allows at most 12 entries, got " + offers.size() + "; e.g. {\"lunch\":{\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}}");
                validatedOffers = new java.util.LinkedHashMap<>();
                for (var entry : offers.entrySet()) {
                    if (!entry.getKey().matches("[a-z0-9_-]{1,32}"))
                        throw new IllegalArgumentException("offers key '" + entry.getKey() + "' must be 1-32 lowercase letters, digits, '_' or '-'; e.g. \"lunch\"");
                    Barter offer = GSON.fromJson(entry.getValue(), Barter.class);
                    offer.validate();
                    validatedOffers.put(entry.getKey(), offer);
                }
            }
            // Every extension field is prepared before anything is mutated, so one bad field rejects the whole decision.
            var context = new DecisionContext(server, game.configuration(), settings, state, game.kingdoms(),
                (id, category, summary) -> game.appendEvent(server, id, category, summary), response);
            var appliers = new java.util.ArrayList<Runnable>();
            for (var entry : response.entrySet()) {
                DecisionHandler handler = DecisionHandlers.get(entry.getKey());
                if (handler != null) appliers.add(handler.prepare(context, entry.getValue()));
            }
            validated = true;
            snapshot = KingdomSnapshot.capture(game.kingdoms());
            if (validatedOffers != null) state.offers = validatedOffers;
            if (response.has("knowledge")) {
                var notes = new com.swishhyy.artificialsovereignty.knowledge.KnowledgeNotes();
                for (var query : response.getAsJsonArray("knowledge")) {
                    String term = query.getAsString();
                    if (term.startsWith("library:")) {
                        var library = com.swishhyy.artificialsovereignty.library.StarterLibrary.active();
                        String id = term.substring("library:".length());
                        Object design = library.jobs().containsKey(id) ? library.jobs().get(id).machine()
                            : library.buildings().containsKey(id) ? library.buildings().get(id).blueprint() : null;
                        notes.add(term, term + "=" + (design == null ? "no such entry; jobs " + library.jobs().keySet()
                            + ", buildings " + library.buildings().keySet() : GSON.toJson(design)));
                        continue;
                    }
                    if (term.startsWith("template:") || term.startsWith("blueprint:")) {
                        String id = term.substring(term.indexOf(':') + 1);
                        Object design = term.startsWith("template:") ? state.templates.get(id) : state.blueprints.get(id);
                        notes.add(term, term + "=" + GSON.toJson(design));
                        continue;
                    }
                    var reference = com.swishhyy.artificialsovereignty.llm.KingReference.answer(term)
                        .or(() -> com.swishhyy.artificialsovereignty.world.observation.SectionQuery.answer(term, () -> new com.swishhyy.artificialsovereignty.world.observation.ObservationContext(
                            server, game.configuration(), settings, state, game.kingEntity(server, state), game.kingdoms())));
                    if (reference.isPresent()) {
                        notes.add(term, reference.get());
                        continue;
                    }
                    var liveAnswer = com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeAnswers.answer(server, state, game.kingEntity(server, state), term);
                    if (liveAnswer.isPresent()) {
                        notes.add(term, liveAnswer.get());
                        continue;
                    }
                    String lower = term.toLowerCase(java.util.Locale.ROOT);
                    notes.add(term, term + ": " + com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog.search(term)
                        + " item IDs: " + net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet().stream()
                            .map(Object::toString).filter(id -> id.contains(lower)).limit(24).toList()
                        + " block IDs: " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().stream()
                            .map(Object::toString).filter(id -> id.contains(lower)).limit(24).toList());
                }
                state.knowledgeNotes = safe(notes.render(), com.swishhyy.artificialsovereignty.knowledge.KnowledgeNotes.MAX_CHARACTERS);
                // Answers wait for a review two minutes on: a King that asks in every decision would otherwise
                // turn its questions into a model call every few seconds.
                state.nextReviewTick = Math.min(state.nextReviewTick,
                    server.getTickCount() + com.swishhyy.artificialsovereignty.world.ReviewPacing.ROUTINE_SPACING_TICKS);
            }
            if (blueprint != null) state.blueprints.put(blueprint.id(), blueprint);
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
                state.objective = safe(response.get("objective").getAsString(), KingDecision.MAX_OBJECTIVE_CHARS);
            if (response.has("memory") && response.get("memory").isJsonPrimitive())
                state.memory = safe(response.get("memory").getAsString(), KingDecision.MAX_MEMORY_CHARS);
            if (machine != null) {
                int version = TemplateLifecycle.publish(state, machine);
                boolean assignAll = response.has("assignAll")
                    && response.get("assignAll").getAsBoolean();
                if (assignAll) {
                    for (CitizenState worker : state.workers) {
                        worker.assign(machine.id());
                    }
                }
                game.appendEvent(server, settings.id(), "template", "King published behavior " + machine.id() + " v" + version);
            }
            applyAssignments(server, settings, state, response);
            com.swishhyy.artificialsovereignty.diplomacy.StanceChanges.record(state.government.relationships, government.relationships, response,
                server.overworld().getGameTime() / 24000L, state.relations().foreign(), (category, text) -> game.appendEvent(server, settings.id(), category, text));
            state.government = government;
            if (response.has("diplomacy") && response.get("diplomacy").isJsonObject()) {
                for (var entry : response.getAsJsonObject("diplomacy").entrySet())
                    if (!game.deliver(server, settings.id(), entry.getKey(), safe(entry.getValue().getAsString(), 300), game.kingEntity(server, state)))
                        game.appendEvent(server, settings.id(), "diplomacy_undelivered", safe(entry.getKey(), 64)
                            + " did not receive your message: unknown or fallen King, full inbox, or (messenger mode) no envoy in person.");
            }
            appliers.forEach(Runnable::run);
            committed = true;
            // Entity and chat effects follow the commit point: a snapshot cannot undo them, and their failure
            // must not skip the acknowledgement and save of the committed decision.
            afterCommit(server, settings, "renaming titled citizens", () -> renameTitled(server, settings, state, response));
            if (response.has("recruit") && response.get("recruit").getAsInt() > 0) afterCommit(server, settings, "recruitment", () -> {
                if (!game.recruit(server, settings.id())) {
                    game.appendEvent(server, settings.id(), "recruitment_failed", "Recruitment failed: " + game.recruitFailure(server, settings.id()));
                } else if (response.has("recruitTemplate")) {
                    String template = response.get("recruitTemplate").getAsString();
                    if (state.templates.containsKey(template)) state.workers.getLast().assign(template);
                    else skipped(server, settings, "recruitTemplate", template);
                }
            });
            if (response.has("message") && response.get("message").isJsonPrimitive()) afterCommit(server, settings, "the King's message", () -> {
                String speech = safe(response.get("message").getAsString(), KingdomChat.MAX_SPEECH_CHARS);
                if (!speech.isBlank()) {
                    game.appendEvent(server, settings.id(), "king_message", speech);
                    Component line = KingdomChat.kingSays(settings.id(), speech);
                    if (replyTo != null) {
                        replyTo.sendSystemMessage(line);
                        game.interactions.recordReply(settings.id(), replyTo, speech);
                    } else if (server.getTickCount() - lastAnnouncement.getOrDefault(settings.id(), Long.MIN_VALUE / 2) >= ANNOUNCEMENT_GAP_TICKS
                        && repeatedSpeech.allow(settings.id(), speech, server.getTickCount())) {
                        lastAnnouncement.put(settings.id(), (long) server.getTickCount());
                        KingdomChat.broadcast(server, line);
                    }
                }
            });
            Correspondence.acknowledge(state.inbox, sentInbox);
            if (!state.inbox.isEmpty()) state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
            if (response.has(com.swishhyy.artificialsovereignty.llm.KingDecision.IGNORED))
                game.appendEvent(server, settings.id(), "decision_note", "Adjusted the decision's shape: " + response.get(
                    com.swishhyy.artificialsovereignty.llm.KingDecision.IGNORED) + ". Unknown fields changed nothing; query field:NAME for the real ones.");
            game.appendEvent(server, settings.id(), "decision", "Objective: " + safe(state.objective, 200));
            game.save();
            return null;
        } catch (RuntimeException exception) {
            boolean rolledBack = snapshot != null && !committed;
            if (rolledBack) {
                snapshot.restore(game.kingdoms());
                game.integrity().decisionRolledBack();
                game.appendEvent(server, settings.id(), "decision_rolled_back",
                    "A validated decision failed while applying and every change was undone: " + safe(exception.getMessage(), 200));
            }
            Rejection rejection = new Rejection(exception.getMessage() == null ? exception.getClass().getSimpleName()
                : safe(exception.getMessage(), 300), !validated || rolledBack);
            if (quiet) return rejection;
            state.failedRequests++;
            state.nextReviewTick = server.getTickCount() + 1200;
            game.appendEvent(server, settings.id(), "decision_rejected", safe(exception.getMessage(), 200));
            ArtificialSovereignty.LOGGER.warn("Rejected King {} decision: {}", settings.id(),
                safe(exception.getMessage(), 300));
            if (replyTo != null) replyTo.sendSystemMessage(KingdomChat.notice(settings.id(), MessageTone.ERROR,
                "Decision rejected; operators can read why in the panel Journal.", ""));
            return rejection;
        }
    }

    /** Key of "assignments" that applies to every citizen not named individually. */
    static final String ALL_CITIZENS = "all";

    private void applyAssignments(MinecraftServer server, ModConfiguration.King settings, KingdomState state, JsonObject response) {
        java.util.function.BiConsumer<String, String> events = (category, text) -> game.appendEvent(server, settings.id(), category, text);
        Runnable handOver = () -> {}; // after the citizens' own assignments, which would otherwise replace it
        if (response.has("kingBehavior")) {
            String template = response.get("kingBehavior").getAsString();
            if (!com.swishhyy.artificialsovereignty.world.library.LibraryJobs.ensure(state, template, events)) skipped(server, settings, "kingBehavior", template);
            else {
                String labour = state.workers.isEmpty() || game.configuration().rules().kingMayLabour() ? null : com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.labour(state.templates.get(template));
                if (labour == null) state.kingBehavior.assign(template);
                else handOver = () -> {
                    CitizenState hand = com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.handFor(state, template);
                    if (template.equals(hand.template) && !hand.completed) return;
                    hand.assign(template);
                    game.appendEvent(server, settings.id(), "decision_note", "kingBehavior: " + safe(template, 64) + " uses " + labour
                        + ", which is labour, so your citizen " + com.swishhyy.artificialsovereignty.identity.PersonalNames.of(hand.uuid, hand.givenName)
                        + " does it while you keep court. Name citizens in assignments to choose who.");
                };
            }
        } else if (state.workers.isEmpty() && response.has("behavior") && !response.has("assignments") && !response.has("assign")
            && (state.kingBehavior.template == null || state.kingBehavior.completed)) {
            // With no citizens and an idle body, a new job assigned to nobody can only be meant for the King itself.
            String template = response.getAsJsonObject("behavior").get("id").getAsString();
            if (state.templates.containsKey(template)) {
                state.kingBehavior.assign(template);
                game.appendEvent(server, settings.id(), "decision_note", "No citizens yet and your body was idle, so you now run job " + template + " yourself.");
            }
        }
        if (response.has("assignments") && response.get("assignments").isJsonObject()) {
            var assignments = response.getAsJsonObject("assignments");
            // "all" sets the job of every citizen the decision does not name one for.
            for (var citizen : state.workers) if (keyFor(assignments, citizen) != null || assignments.has(ALL_CITIZENS)) {
                String key = keyFor(assignments, citizen);
                String template = assignments.get(key != null ? key : ALL_CITIZENS).getAsString();
                // Restating a citizen's current template keeps its arguments, and its progress while it still runs.
                boolean restated = template.equals(citizen.template);
                if (restated && !citizen.completed) continue;
                if (com.swishhyy.artificialsovereignty.world.library.LibraryJobs.ensure(state, template, events))
                    citizen.assign(template, restated ? citizen.arguments : null);
                else skipped(server, settings, "assignments." + citizen.uuid, template);
            }
            var named = new java.util.ArrayList<String>();
            for (String key : assignments.keySet())
                if (!key.equals(ALL_CITIZENS) && state.workers.stream().noneMatch(citizen -> key.equals(keyFor(assignments, citizen))))
                    named.add(safe(key, 40));
            if (!named.isEmpty()) game.appendEvent(server, settings.id(), "decision_note", "assignments skipped " + named
                + ": no citizen has that UUID or name (use all for every citizen, kingBehavior for yourself)");
        }
        handOver.run();
        if (response.has("titles") && response.get("titles").isJsonObject()) {
            var titles = response.getAsJsonObject("titles");
            for (var citizen : state.workers) if (keyFor(titles, citizen) != null)
                citizen.title = safe(titles.get(keyFor(titles, citizen)).getAsString(), 40);
        }
    }

    /** The key naming this citizen: its UUID, or its personal name in any case; null when neither is there. */
    private static String keyFor(JsonObject keyed, com.swishhyy.artificialsovereignty.world.CitizenState citizen) {
        if (keyed.has(citizen.uuid)) return citizen.uuid;
        String name = com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName);
        for (String key : keyed.keySet()) if (key.equalsIgnoreCase(name)) return key;
        return null;
    }

    /** Shows committed titles on loaded villagers' name tags. */
    private void renameTitled(MinecraftServer server, ModConfiguration.King settings, KingdomState state, JsonObject response) {
        if (!response.has("titles") || !response.get("titles").isJsonObject()) return;
        var titles = response.getAsJsonObject("titles");
        for (var citizen : state.workers) if (keyFor(titles, citizen) != null) {
            Citizen entity = game.villagerEntity(server, citizen.uuid);
            if (entity != null) entity.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.citizen(settings.id(), state, citizen.title, citizen.uuid, citizen.givenName));
        }
    }

    /** Runs one post-commit effect; a failure is logged and journaled, and the committed decision still stands. */
    private void afterCommit(MinecraftServer server, ModConfiguration.King settings, String effect, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            ArtificialSovereignty.LOGGER.error("King {}: {} failed after its decision was applied", settings.id(), effect, failure);
            game.appendEvent(server, settings.id(), "decision_effect_failed", effect + " failed: " + safe(failure.getMessage(), 200));
        }
    }

    /** Legacy assignment fields name a template that does not exist; tell the King instead of skipping silently. */
    private void skipped(MinecraftServer server, ModConfiguration.King settings, String field, String template) {
        game.appendEvent(server, settings.id(), "assignment_skipped", field + ": no template named " + safe(template, 64));
    }

}
