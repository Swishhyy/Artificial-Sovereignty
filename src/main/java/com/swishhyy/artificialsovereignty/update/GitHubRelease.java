package com.swishhyy.artificialsovereignty.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/** The fields of one GitHub Releases API entry the updater reads. Everything here is untrusted text. */
public record GitHubRelease(String tag, String notes, boolean prerelease, boolean draft, List<Asset> assets) {
    public record Asset(String name, String url, long size) {}

    /** Accepts the single-object {@code /releases/latest} reply or the array {@code /releases} reply. */
    public static List<GitHubRelease> parse(String json) {
        JsonElement root = JsonParser.parseString(json);
        List<GitHubRelease> releases = new ArrayList<>();
        if (root.isJsonArray()) {
            for (JsonElement entry : root.getAsJsonArray()) if (entry.isJsonObject()) releases.add(of(entry.getAsJsonObject()));
        } else if (root.isJsonObject()) {
            releases.add(of(root.getAsJsonObject()));
        }
        return releases;
    }

    private static GitHubRelease of(JsonObject release) {
        List<Asset> assets = new ArrayList<>();
        if (release.get("assets") instanceof JsonArray array) {
            for (JsonElement entry : array) {
                if (!(entry instanceof JsonObject asset)) continue;
                String name = text(asset, "name");
                String url = text(asset, "browser_download_url");
                long size = asset.has("size") && asset.get("size").isJsonPrimitive() ? asset.get("size").getAsLong() : -1;
                if (!name.isEmpty() && !url.isEmpty()) assets.add(new Asset(name, url, size));
            }
        }
        return new GitHubRelease(text(release, "tag_name"), text(release, "body"),
            flag(release, "prerelease"), flag(release, "draft"), List.copyOf(assets));
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static boolean flag(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }
}
