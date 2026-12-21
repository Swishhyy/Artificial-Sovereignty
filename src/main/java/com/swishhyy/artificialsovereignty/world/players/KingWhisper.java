package com.swishhyy.artificialsovereignty.world.players;

import java.util.Locale;
import java.util.Set;

/** Parses "msg|tell|w TARGET TEXT" so a King can be messaged like a player. Minecraft-free for tests. */
public record KingWhisper(String target, String text) {
    private static final Set<String> ALIASES = Set.of("msg", "tell", "w");
    public static final int MAX_TEXT = 300;

    /** The whisper, or null when the command is not a private message with a target and text. */
    public static KingWhisper parse(String command) {
        if (command == null) return null;
        String trimmed = command.strip();
        if (trimmed.startsWith("/")) trimmed = trimmed.substring(1);
        String[] parts = trimmed.split("\\s+", 3);
        if (parts.length < 3 || !ALIASES.contains(parts[0].toLowerCase(Locale.ROOT))) return null;
        String text = parts[2].strip();
        if (text.isEmpty() || text.length() > MAX_TEXT) return null;
        return new KingWhisper(parts[1], text);
    }
}
