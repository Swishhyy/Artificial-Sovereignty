package com.swishhyy.artificialsovereignty.identity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A kingdom's self-chosen name, colors, banner, naming notes and customs. Persisted on the kingdom and kept
 * through succession; parsed strictly from King output.
 */
public final class KingdomIdentity {
    public static final int MAX_NAME = 48;
    public static final int MAX_EMBLEM = 32;
    public static final int MAX_CITIZEN_NAMING = 120;
    public static final int MAX_SETTLEMENTS = 16;
    public static final int MAX_SETTLEMENT_NAME = 48;
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern PLACE = Pattern.compile("[a-z0-9_-]{1,32}");
    public static final int MAX_DISTRICTS = 8;
    public static final int MAX_CUSTOMS = 6;
    public static final int MAX_CUSTOM = 100;
    public static final int MIN_DISTRICT_RADIUS = 4;
    public static final int MAX_DISTRICT_RADIUS = 128;
    private static final int MAX_COORDINATE = 30_000_000;
    private static final Set<String> KEYS = Set.of("name", "colors", "emblem", "settlementNames", "citizenNaming", "banner", "districts", "customs");
    private static final Set<String> DISTRICT_KEYS = Set.of("name", "x", "z", "radius");
    private static final Set<String> COLOR_KEYS = Set.of("primary", "secondary");

    public String name;
    public String primary;
    public String secondary;
    public String emblem;
    public Map<String, String> settlementNames = new LinkedHashMap<>();
    public String citizenNaming;
    /** Null when the King chose no banner. */
    public BannerDesign banner;
    /** Named square areas (centre x,z and radius) in the kingdom's home dimension; null in older saves. */
    public Map<String, District> districts = new LinkedHashMap<>();
    /** Short traditions and traits of the ruler and people, in the King's words; null in older saves. */
    public List<String> customs = new ArrayList<>();

    public record District(String name, int x, int z, int radius) {
        public boolean contains(int px, int pz) {
            return Math.abs(px - x) <= radius && Math.abs(pz - z) <= radius;
        }
    }

    /** 0xRRGGBB, or Palette.NO_COLOR when a hand-edited save holds something else, so the tick never fails on it. */
    public int primaryRgb() {
        return rgb(primary);
    }

    public int secondaryRgb() {
        return rgb(secondary);
    }

    private static int rgb(String hex) {
        return hex != null && COLOR.matcher(hex).matches() ? Palette.parseHex(hex) : Palette.NO_COLOR;
    }

    /** Parses a whole replacement identity; throws IllegalArgumentException naming the offending part. */
    public static KingdomIdentity parse(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("identity must be an object");
        JsonObject object = value.getAsJsonObject();
        for (String key : object.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("identity has unknown key " + key + "; allowed " + KEYS);
        KingdomIdentity identity = new KingdomIdentity();
        // A missing name or colors keeps the kingdom's current one (see IdentityHandler); both stay null here.
        if (object.has("name")) identity.name = text(object.get("name"), "identity.name", MAX_NAME);
        if (object.has("colors")) {
            if (!object.get("colors").isJsonObject())
                throw new IllegalArgumentException("identity.colors must be {\"primary\":\"#RRGGBB\",\"secondary\":\"#RRGGBB\"}");
            JsonObject colors = object.getAsJsonObject("colors");
            for (String key : colors.keySet())
                if (!COLOR_KEYS.contains(key)) throw new IllegalArgumentException("identity.colors has unknown key " + key);
            identity.primary = color(colors.get("primary"), "identity.colors.primary");
            identity.secondary = color(colors.get("secondary"), "identity.colors.secondary");
        }
        if (object.has("emblem")) identity.emblem = text(object.get("emblem"), "identity.emblem", MAX_EMBLEM);
        if (object.has("citizenNaming")) identity.citizenNaming = text(object.get("citizenNaming"), "identity.citizenNaming", MAX_CITIZEN_NAMING);
        if (object.has("settlementNames")) {
            if (!object.get("settlementNames").isJsonObject())
                throw new IllegalArgumentException("identity.settlementNames must be an object of place id to name");
            var settlements = object.getAsJsonObject("settlementNames");
            if (settlements.size() > MAX_SETTLEMENTS)
                throw new IllegalArgumentException("identity.settlementNames allows at most " + MAX_SETTLEMENTS + " entries");
            for (var entry : settlements.entrySet()) {
                if (!PLACE.matcher(entry.getKey()).matches())
                    throw new IllegalArgumentException("identity.settlementNames key " + entry.getKey() + " must match " + PLACE);
                identity.settlementNames.put(entry.getKey(),
                    text(entry.getValue(), "identity.settlementNames." + entry.getKey(), MAX_SETTLEMENT_NAME));
            }
        }
        if (object.has("banner")) identity.banner = BannerDesign.parse(object.get("banner"));
        if (object.has("districts")) parseDistricts(object.get("districts"), identity.districts);
        if (object.has("customs")) {
            if (!object.get("customs").isJsonArray() || object.getAsJsonArray("customs").size() > MAX_CUSTOMS)
                throw new IllegalArgumentException("identity.customs must be a list of at most " + MAX_CUSTOMS + " short texts");
            for (JsonElement custom : object.getAsJsonArray("customs"))
                identity.customs.add(text(custom, "identity.customs entry", MAX_CUSTOM));
        }
        return identity;
    }

    private static void parseDistricts(JsonElement value, Map<String, District> into) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("identity.districts must be an object of id to {name,x,z,radius}");
        var districts = value.getAsJsonObject();
        if (districts.size() > MAX_DISTRICTS) throw new IllegalArgumentException("identity.districts allows at most " + MAX_DISTRICTS + " entries");
        for (var entry : districts.entrySet()) {
            String field = "identity.districts." + entry.getKey();
            if (!PLACE.matcher(entry.getKey()).matches()) throw new IllegalArgumentException(field + " key must match " + PLACE);
            if (!entry.getValue().isJsonObject()) throw new IllegalArgumentException(field + " must be {name,x,z,radius}");
            JsonObject district = entry.getValue().getAsJsonObject();
            for (String key : district.keySet()) if (!DISTRICT_KEYS.contains(key)) throw new IllegalArgumentException(field + " has unknown key " + key);
            into.put(entry.getKey(), new District(text(district.get("name"), field + ".name", MAX_SETTLEMENT_NAME),
                integer(district.get("x"), field + ".x", -MAX_COORDINATE, MAX_COORDINATE),
                integer(district.get("z"), field + ".z", -MAX_COORDINATE, MAX_COORDINATE),
                integer(district.get("radius"), field + ".radius", MIN_DISTRICT_RADIUS, MAX_DISTRICT_RADIUS)));
        }
    }

    /** Name of the first district containing the column, or null. */
    public String districtAt(int x, int z) {
        if (districts == null) return null;
        for (District district : districts.values()) if (district.contains(x, z)) return district.name();
        return null;
    }

    private static int integer(JsonElement element, String field, int min, int max) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double number = element.getAsDouble();
        if (number != Math.rint(number) || number < min || number > max) throw new IllegalArgumentException(field + " must be a whole number " + min + "-" + max);
        return (int) number;
    }

    /** Compact one-line summary for the King's own observation. */
    public String summary() {
        StringBuilder text = new StringBuilder(name).append(" colors ").append(primary).append('/').append(secondary);
        if (emblem != null) text.append(" emblem ").append(emblem);
        if (citizenNaming != null) text.append(" citizen naming: ").append(citizenNaming);
        if (settlementNames != null && !settlementNames.isEmpty()) text.append(" settlements ").append(settlementNames);
        if (banner != null) text.append(" banner ").append(banner);
        if (customs != null && !customs.isEmpty()) text.append(" customs ").append(customs);
        if (districts != null && !districts.isEmpty()) {
            text.append(" districts");
            districts.forEach((id, d) -> text.append(' ').append(id).append('=').append(d.name()).append('@').append(d.x()).append(',').append(d.z()).append('r').append(d.radius()));
        }
        return text.toString();
    }

    private static String color(JsonElement element, String field) {
        String value = text(element, field, 7);
        if (!COLOR.matcher(value).matches()) throw new IllegalArgumentException(field + " must be #RRGGBB, got " + value);
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    /** Printable text only: control characters and the legacy formatting sign would corrupt name tags. */
    public static String text(JsonElement element, String field, int maxLength) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > maxLength) throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (Character.isISOControl(character) || character == '§' || Character.getType(character) == Character.FORMAT)
                throw new IllegalArgumentException(field + " may not contain control or formatting characters");
        }
        return value;
    }
}
