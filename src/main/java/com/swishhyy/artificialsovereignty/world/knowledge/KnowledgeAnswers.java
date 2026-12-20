package com.swishhyy.artificialsovereignty.world.knowledge;

import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.crafting.RecipeKnowledge;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;
import java.util.Optional;

/**
 * Routes a prefixed King knowledge query to the live recipe or registry answerer and records every
 * successful answer in the kingdom's knowledge ledger. Read-only towards the world; server thread.
 */
public final class KnowledgeAnswers {
    private static final long TICKS_PER_DAY = 24000L;

    private KnowledgeAnswers() {}

    /** Empty when {@code term} is not a prefixed query; otherwise the bounded answer or why it failed. */
    public static Optional<String> answer(MinecraftServer server, KingdomState kingdom, Citizen king, String term) {
        try {
            Optional<KnowledgeQuery> parsed = KnowledgeQuery.parse(term);
            if (parsed.isEmpty()) return Optional.empty();
            String answer = live(server, kingdom, king, parsed.get(), term);
            kingdom.knowledgeLedger().remember(parsed.get().term(), answer, server.overworld().getGameTime() / TICKS_PER_DAY);
            if (parsed.get().kind() == KnowledgeQuery.Kind.RECIPE) kingdom.recipeBook().lookedUp(parsed.get().subject(), answer);
            return Optional.of(answer);
        } catch (IllegalArgumentException invalid) {
            return Optional.of(term + ": " + invalid.getMessage());
        }
    }

    /** The answer without recording it, for automatic retrieval. */
    static String live(MinecraftServer server, KingdomState kingdom, Citizen king, KnowledgeQuery query, String term) {
        return switch (query.kind()) {
            case RECIPE, USES, TOOL, WORKSTATION -> RecipeKnowledge.answer(server, query, term);
            case REQUIRES -> RecipeKnowledge.plan(server, term, query.subject(), Map.of(), false);
            case OBTAIN -> ObtainKnowledge.answer(server, term, query.subject(), king == null ? null : (ServerLevel) king.level(),
                king == null ? null : king.blockPosition());
            case CRAFTABLE -> RecipeKnowledge.plan(server, term, query.subject(), KingdomStock.of(kingdom, king), true);
            default -> {
                ServerLevel level = king == null ? null : (ServerLevel) king.level();
                yield RegistryKnowledge.answer(server, query, term, level, king == null ? null : king.blockPosition());
            }
        };
    }
}
