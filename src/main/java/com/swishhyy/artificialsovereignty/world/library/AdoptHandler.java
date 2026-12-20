package com.swishhyy.artificialsovereignty.world.library;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.library.Adoption;
import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.world.behavior.TemplateComposition;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Applies "adopt": publishes the King's own copies of library jobs and buildings. Storage values must name a
 * storage the kingdom has registered (or registers in the same decision), so an adopted job never starts pointing
 * at a chest that does not exist; hunting jobs need the server to allow hunting.
 */
public final class AdoptHandler implements DecisionHandler {
    static final Set<String> STORAGE_PARAMETERS = Set.of("storage", "from", "to");
    static final int MAX_BLUEPRINTS = 64;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        List<Adoption.Adopted> adopted = Adoption.parse(value, StarterLibrary.active());
        var kingdom = context.kingdom();
        Set<String> storages = new HashSet<>(kingdom.construction().storage().sites.keySet());
        JsonElement registering = context.field("storage");
        if (registering != null && registering.isJsonObject()) storages.addAll(registering.getAsJsonObject().keySet());
        int newBlueprints = 0;
        for (Adoption.Adopted entry : adopted) {
            if (entry.job() != null) {
                TemplateComposition.verify(kingdom, entry.job());
                for (var parameter : entry.job().parametersOrEmpty().entrySet())
                    if (STORAGE_PARAMETERS.contains(parameter.getKey()) && !storages.contains(parameter.getValue()))
                        throw new IllegalArgumentException("adopt." + entry.libraryId() + ": " + parameter.getKey() + " '" + parameter.getValue()
                            + "' is not a registered storage. Registered: " + storages + ". Register one first, e.g. \"storage\":{\""
                            + parameter.getValue() + "\":{\"x\":0,\"y\":64,\"z\":0}} at a real chest, or pass another name.");
                boolean hunts = entry.job().states().values().stream().anyMatch(state -> state.action().equals("hunt"));
                if (hunts && !FarmingSettings.active().allowHunting())
                    throw new IllegalArgumentException("adopt." + entry.libraryId() + ": this server does not allow hunting");
            } else if (!kingdom.blueprints.containsKey(entry.building().id())) newBlueprints++;
        }
        if (kingdom.blueprints.size() + newBlueprints > MAX_BLUEPRINTS)
            throw new IllegalArgumentException("adopt: the kingdom already keeps " + kingdom.blueprints.size() + " of " + MAX_BLUEPRINTS + " blueprints");
        return () -> {
            for (Adoption.Adopted entry : adopted) {
                if (entry.job() != null) TemplateLifecycle.publish(kingdom, entry.job());
                else kingdom.blueprints.put(entry.building().id(), entry.building());
                context.events().append(context.kingId(), "adopted", "Adopted library " + (entry.job() != null ? "job " : "building ")
                    + entry.libraryId() + (entry.job() != null ? " as " + entry.job().id() : " as " + entry.building().id()));
            }
        };
    }
}
