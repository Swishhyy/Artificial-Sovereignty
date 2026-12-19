package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

/** Stage a validated change on a detached copy so a bad law cannot alter the live government. */
public final class GovernmentPlan {
    private static final Gson GSON = new Gson();
    private GovernmentPlan() {}

    public static Government preview(Government current, JsonObject response, int maxRadius) {
        if (!response.has("government") || !response.get("government").isJsonObject()) return current;
        JsonObject decision = response.getAsJsonObject("government");
        Government government = GSON.fromJson(GSON.toJsonTree(current), Government.class);
        if (decision.has("name")) government.name = decision.get("name").getAsString();
        if (decision.has("constitution")) government.constitution = decision.get("constitution").getAsString();
        if (decision.has("radius")) government.radius = Math.max(8, Math.min(maxRadius, decision.get("radius").getAsInt()));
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
                if (office.getValue().getAsString().isBlank()) {
                    government.offices.remove(office.getKey());
                    continue;
                }
                if (government.offices.size() >= 32 && !government.offices.containsKey(office.getKey()))
                    throw new IllegalArgumentException("government offices allows at most 32 offices; blank one out with \"office\":\"\" first");
                government.offices.put(office.getKey(), office.getValue().getAsString());
            }
        }
        return government;
    }
}
