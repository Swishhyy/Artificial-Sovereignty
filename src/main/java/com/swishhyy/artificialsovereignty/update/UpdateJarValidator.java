package com.swishhyy.artificialsovereignty.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Checks a downloaded or staged jar before it can go near the mods folder: size cap, optional SHA-256,
 * every entry readable (CRC-checked) within entry and size bounds, and a fabric.mod.json naming this mod
 * at the expected version. Throws {@link IOException} with a short reason on any failure.
 */
public final class UpdateJarValidator {
    public static final String MOD_ID = "artificial-sovereignty";
    private static final String MOD_JSON = "fabric.mod.json";
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final int READ_BUFFER = 8192;

    private UpdateJarValidator() {}

    public static void validate(Path jar, String expectedVersion, String expectedSha256) throws IOException {
        long size = Files.size(jar);
        if (size <= 0 || size > UpdateLimits.MAX_JAR_BYTES) throw new IOException("Jar size " + size + " is outside the allowed range");
        if (expectedSha256 != null && !expectedSha256.equalsIgnoreCase(sha256(jar)))
            throw new IOException("SHA-256 does not match the published checksum");
        String modJson = readArchive(jar);
        if (modJson == null) throw new IOException("Jar has no " + MOD_JSON);
        JsonObject metadata;
        try {
            JsonElement parsed = JsonParser.parseString(modJson);
            if (!parsed.isJsonObject()) throw new IOException(MOD_JSON + " is not an object");
            metadata = parsed.getAsJsonObject();
        } catch (JsonParseException exception) {
            throw new IOException(MOD_JSON + " is not valid JSON", exception);
        }
        if (!MOD_ID.equals(string(metadata, "id"))) throw new IOException("Jar is not the " + MOD_ID + " mod");
        if (!expectedVersion.equals(string(metadata, "version")))
            throw new IOException("Jar version does not match release " + expectedVersion);
    }

    /** Parses the first token of a published {@code .sha256} file ({@code <hex>  <file name>}). */
    public static String parseChecksum(String published) throws IOException {
        String token = published == null ? "" : published.strip().split("\\s+", 2)[0];
        if (!SHA256.matcher(token).matches()) throw new IOException("Published checksum is not a SHA-256 value");
        return token.toLowerCase(Locale.ROOT);
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[READ_BUFFER];
            for (int read; (read = input.read(buffer)) > 0; ) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Every Java runtime provides SHA-256", exception);
        }
    }

    /** Reads every entry so a truncated or corrupt archive fails here; returns fabric.mod.json or null. */
    private static String readArchive(Path jar) throws IOException {
        String modJson = null;
        int entries = 0;
        long total = 0;
        byte[] buffer = new byte[READ_BUFFER];
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> all = zip.entries();
            while (all.hasMoreElements()) {
                ZipEntry entry = all.nextElement();
                if (++entries > UpdateLimits.MAX_ARCHIVE_ENTRIES) throw new IOException("Jar has too many entries");
                if (entry.isDirectory()) continue;
                boolean isModJson = MOD_JSON.equals(entry.getName());
                ByteArrayOutputStream kept = isModJson ? new ByteArrayOutputStream() : null;
                try (InputStream input = zip.getInputStream(entry)) {
                    for (int read; (read = input.read(buffer)) > 0; ) {
                        total += read;
                        if (total > UpdateLimits.MAX_UNCOMPRESSED_BYTES) throw new IOException("Jar expands beyond the size limit");
                        if (kept != null) {
                            if (kept.size() + read > UpdateLimits.MAX_MOD_JSON_BYTES) throw new IOException(MOD_JSON + " is too large");
                            kept.write(buffer, 0, read);
                        }
                    }
                }
                if (kept != null) modJson = kept.toString(StandardCharsets.UTF_8);
            }
        } catch (ZipException exception) {
            throw new IOException("Jar is not a readable archive", exception);
        }
        return modJson;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
