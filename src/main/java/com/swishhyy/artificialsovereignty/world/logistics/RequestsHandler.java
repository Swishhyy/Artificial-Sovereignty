package com.swishhyy.artificialsovereignty.world.logistics;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.MaterialRequest;
import com.swishhyy.artificialsovereignty.logistics.RequestsField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Applies "requests": named storages and projects must exist; items resolve against the live registry. */
public final class RequestsHandler implements DecisionHandler {
    private static final String PROJECT_PREFIX = "project:";

    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        var kingdom = context.kingdom();
        var storages = kingdom.construction == null ? Set.<String>of() : kingdom.construction.storage().sites.keySet();
        var projects = kingdom.construction == null ? Set.<String>of() : kingdom.construction.projects.keySet();
        Map<String, RequestsField.Order> orders = RequestsField.parse(value);
        Set<String> ids = new HashSet<>(kingdom.economy().requests.keySet());
        Map<String, MaterialRequest> created = new LinkedHashMap<>();
        for (var entry : orders.entrySet()) {
            String id = entry.getKey();
            RequestsField.Order order = entry.getValue();
            if (order == null) {
                if (!ids.remove(id)) throw new IllegalArgumentException("Cannot cancel unknown request " + id);
                continue;
            }
            boolean project = order.to().startsWith(PROJECT_PREFIX);
            String target = project ? order.to().substring(PROJECT_PREFIX.length()) : order.to();
            if (!(project ? projects : storages).contains(target))
                throw new IllegalArgumentException("Request " + id + ": unknown " + (project ? "project " : "storage ") + target);
            if (order.from() != null && !storages.contains(order.from()))
                throw new IllegalArgumentException("Request " + id + ": unknown source storage " + order.from());
            MaterialRequest request = new MaterialRequest();
            request.item = ItemNames.resolve(context, order.item());
            request.count = order.count();
            request.to = order.to();
            request.from = order.from();
            request.priority = order.priority();
            request.createdDay = context.day();
            created.put(id, request);
            ids.add(id);
        }
        if (ids.size() > EconomyRecords.MAX_REQUESTS)
            throw new IllegalArgumentException("At most " + EconomyRecords.MAX_REQUESTS + " material requests; cancel some first");
        return () -> {
            var requests = kingdom.economy().requests;
            orders.forEach((id, order) -> { if (order == null) requests.remove(id); });
            requests.putAll(created);
        };
    }
}
