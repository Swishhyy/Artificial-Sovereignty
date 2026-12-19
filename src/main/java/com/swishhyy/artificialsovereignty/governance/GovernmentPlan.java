package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

/** Stage a validated change on a detached copy so a bad law cannot alter the live government. */
public final class GovernmentPlan {
    private static final Gson GSON = new Gson();
    private GovernmentPlan() {}

    /** Law revisions are dated day 0; prefer the overload with the current day. */
    public static Government preview(Government current, JsonObject response, int maxRadius) {
        return preview(current, response, maxRadius, 0);
    }

    /** {@code day} dates law revisions and expiry. */
    public static Government preview(Government current, JsonObject response, int maxRadius, long day) {
        if (!response.has("government") || !response.get("government").isJsonObject()) return current;
        JsonObject decision = response.getAsJsonObject("government");
        Government government = GSON.fromJson(GSON.toJsonTree(current), Government.class);
        if (decision.has("name")) government.name = decision.get("name").getAsString();
        if (decision.has("constitution")) government.constitution = decision.get("constitution").getAsString();
        if (decision.has("radius")) government.radius = Math.max(8, Math.min(maxRadius, decision.get("radius").getAsInt()));
        if (decision.has("laws") && decision.get("laws").isJsonObject())
            for (var law : decision.getAsJsonObject("laws").entrySet()) government.setLaw(law.getKey(), law.getValue().getAsString(), day);
        if (decision.has("relationships") && decision.get("relationships").isJsonObject())
            for (var relation : decision.getAsJsonObject("relationships").entrySet())
                government.setRelationship(relation.getKey(), com.swishhyy.artificialsovereignty.diplomacy.StanceOrder.parse(relation.getValue(),
                    "government.relationships." + relation.getKey()).stance());
        if (decision.has("taxBread")) government.taxBread = decision.get("taxBread").getAsInt();
        // Offices first: enforcement authority and polity powers refer to them.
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
        if (decision.has("enforcement")) {
            for (var rule : decision.getAsJsonObject("enforcement").entrySet())
                government.setEnforcement(rule.getKey(), GSON.fromJson(rule.getValue(), Government.Enforcement.class));
        }
        if (decision.has("polity")) {
            if (!decision.get("polity").isJsonObject()) throw new IllegalArgumentException("government.polity must be an object");
            government.polity().apply(decision.getAsJsonObject("polity"), government, day);
        }
        for (var rule : government.enforcement.entrySet())
            if (rule.getValue().authority() != null && !government.offices.containsKey(rule.getValue().authority()))
                throw new IllegalArgumentException("Law " + rule.getKey() + " is enforced by office " + rule.getValue().authority() + ", which was removed");
        government.polity().authority.keySet().removeIf(office -> !government.offices.containsKey(office));
        return government;
    }
}
