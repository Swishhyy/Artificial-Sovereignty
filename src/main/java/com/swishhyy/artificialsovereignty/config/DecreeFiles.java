package com.swishhyy.artificialsovereignty.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Long decrees kept as text files in config/artificial-sovereignty/decrees/, since Minecraft's chat box stops at 256
 * characters. "/sovereignty decree king_2 file:war" sends decrees/war.txt. Names are a plain word, so a decree can
 * never read a file outside that folder.
 */
public final class DecreeFiles {
    public static final String FOLDER = "decrees";
    public static final String PREFIX = "file:";
    /** Longest decree text sent to a King. */
    public static final int MAX_CHARS = 2000;

    /** Follows every decree: without it a King refuses an order it cannot finish in one review. */
    public static final String BINDING = " (Binding order. Kingdoms you know of but cannot locate must be scouted for. If it takes many"
        + " days, set your plan to its steps and start the first now; unmet requirements are steps to do, not reasons to refuse.)";
    /** Longest decree trigger: prefix, order and the note after it. */
    public static final int MAX_TRIGGER_CHARS = "DECREE: ".length() + MAX_CHARS + BINDING.length();

    private DecreeFiles() {}

    /** The order itself, or the named file's text when it is written as file:NAME. */
    public static String resolve(Path configDirectory, String order) throws IOException {
        String trimmed = order.strip();
        if (!trimmed.startsWith(PREFIX)) return trimmed;
        String name = trimmed.substring(PREFIX.length()).strip();
        if (!name.matches("[A-Za-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("Decree file names are 1-32 letters, digits, '_' or '-', for example file:war");
        Path file = configDirectory.resolve(FOLDER).resolve(name + ".txt");
        if (!Files.isRegularFile(file)) throw new IllegalArgumentException("No decree file " + FOLDER + "/" + name + ".txt");
        String text = Files.readString(file, StandardCharsets.UTF_8).replaceAll("\\s+", " ").strip();
        if (text.isEmpty()) throw new IllegalArgumentException("Decree file " + file.getFileName() + " is empty");
        if (text.length() > MAX_CHARS)
            throw new IllegalArgumentException("Decree file " + file.getFileName() + " is " + text.length() + " characters; the limit is " + MAX_CHARS);
        return text;
    }
}
