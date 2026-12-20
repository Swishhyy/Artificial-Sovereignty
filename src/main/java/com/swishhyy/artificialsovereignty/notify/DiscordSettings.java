package com.swishhyy.artificialsovereignty.notify;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Optional Discord webhook for administrators, in config/artificial-sovereignty/discord.json. Server-only: the file is
 * not part of the in-game settings editor, so the URL is never sent to a client, and Kings cannot set or see it.
 *
 * @param webhookUrl     a Discord webhook URL, or empty to send nothing
 * @param mutedCategories event categories never posted (for example {@code "recruitment"})
 */
public record DiscordSettings(String webhookUrl, List<String> mutedCategories) implements SettingsFile.Validated {
    public static final String FILE_NAME = "discord.json";
    // Only Discord's own webhook endpoints: the file cannot be used to send kingdom events anywhere else.
    private static final Pattern WEBHOOK = Pattern.compile(
        "https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d{1,25}/[A-Za-z0-9_-]{1,100}");

    public DiscordSettings {
        if (webhookUrl == null) webhookUrl = "";
        webhookUrl = webhookUrl.strip();
        mutedCategories = mutedCategories == null ? List.of() : List.copyOf(mutedCategories);
    }

    public static DiscordSettings defaults() {
        return new DiscordSettings("", List.of());
    }

    public static DiscordSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, DiscordSettings.class, DiscordSettings::defaults);
    }

    public boolean enabled() {
        return !webhookUrl.isEmpty();
    }

    @Override
    public void validate() {
        if (enabled() && !WEBHOOK.matcher(webhookUrl).matches())
            throw new IllegalArgumentException("webhookUrl must be a Discord webhook URL (https://discord.com/api/webhooks/<id>/<token>) or empty");
        if (mutedCategories.size() > 64) throw new IllegalArgumentException("mutedCategories may list at most 64 categories");
    }
}
