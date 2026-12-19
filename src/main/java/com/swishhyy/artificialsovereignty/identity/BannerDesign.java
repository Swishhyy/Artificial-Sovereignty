package com.swishhyy.artificialsovereignty.identity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A kingdom's banner: a base dye color and up to six vanilla pattern layers, the most a loom allows.
 * Only a design; real banners are made from real items with loom_banner and set up with place_banner.
 */
public record BannerDesign(String base, List<Layer> layers) {
    public static final int MAX_LAYERS = 6;
    public static final List<String> DYES = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
    /** Vanilla loom patterns (minecraft: namespace). */
    public static final Set<String> PATTERNS = Set.of("square_bottom_left", "square_bottom_right", "square_top_left",
        "square_top_right", "stripe_bottom", "stripe_top", "stripe_left", "stripe_right", "stripe_center", "stripe_middle",
        "stripe_downright", "stripe_downleft", "small_stripes", "cross", "straight_cross", "triangle_bottom", "triangle_top",
        "triangles_bottom", "triangles_top", "diagonal_left", "diagonal_up_right", "diagonal_up_left", "diagonal_right",
        "circle", "rhombus", "half_vertical", "half_horizontal", "half_vertical_right", "half_horizontal_bottom", "border",
        "curly_border", "gradient", "gradient_up", "bricks", "globe", "creeper", "skull", "flower", "mojang", "piglin",
        "flow", "guster");
    private static final Set<String> KEYS = Set.of("base", "layers");
    private static final Set<String> LAYER_KEYS = Set.of("pattern", "color");

    public record Layer(String pattern, String color) {
        public Layer {
            if (!PATTERNS.contains(pattern)) throw new IllegalArgumentException("Unknown banner pattern " + pattern + "; use a vanilla loom pattern such as stripe_center");
            dye(color, "banner layer color");
        }

        @Override public String toString() {
            return color + " " + pattern;
        }
    }

    public BannerDesign {
        dye(base, "banner base");
        layers = List.copyOf(layers);
        if (layers.size() > MAX_LAYERS) throw new IllegalArgumentException("A banner holds at most " + MAX_LAYERS + " layers");
    }

    /** {"base":"white","layers":[{"pattern":"stripe_center","color":"red"}]} */
    public static BannerDesign parse(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("identity.banner must be {\"base\":dye,\"layers\":[...]}");
        JsonObject object = value.getAsJsonObject();
        for (String key : object.keySet()) if (!KEYS.contains(key)) throw new IllegalArgumentException("identity.banner has unknown key " + key);
        List<Layer> layers = new ArrayList<>();
        if (object.has("layers")) {
            if (!object.get("layers").isJsonArray()) throw new IllegalArgumentException("identity.banner.layers must be an array");
            for (JsonElement element : object.getAsJsonArray("layers")) {
                if (!element.isJsonObject()) throw new IllegalArgumentException("Each banner layer must be {\"pattern\":id,\"color\":dye}");
                JsonObject layer = element.getAsJsonObject();
                for (String key : layer.keySet()) if (!LAYER_KEYS.contains(key)) throw new IllegalArgumentException("Banner layer has unknown key " + key);
                layers.add(new Layer(string(layer, "pattern"), string(layer, "color")));
                if (layers.size() > MAX_LAYERS) throw new IllegalArgumentException("A banner holds at most " + MAX_LAYERS + " layers");
            }
        }
        return new BannerDesign(string(object, "base"), layers);
    }

    /** True when a banner with these layers (oldest first) is this design so far, possibly unfinished. */
    public boolean startedBy(String bannerBase, List<Layer> existing) {
        return base.equals(bannerBase) && existing.size() <= layers.size() && layers.subList(0, existing.size()).equals(existing);
    }

    /** The layer a loom should add next to a banner this design started, or null when it is finished. */
    public Layer next(List<Layer> existing) {
        return existing.size() < layers.size() ? layers.get(existing.size()) : null;
    }

    public boolean finishedBy(String bannerBase, List<Layer> existing) {
        return base.equals(bannerBase) && layers.equals(existing);
    }

    @Override public String toString() {
        return base + " banner" + (layers.isEmpty() ? "" : " with " + String.join(", ", layers.stream().map(Layer::toString).toList()));
    }

    public static void dye(String color, String field) {
        if (!DYES.contains(color)) throw new IllegalArgumentException(field + " must be a dye color: " + DYES);
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Banner " + key + " must be a string");
        return element.getAsString();
    }
}
