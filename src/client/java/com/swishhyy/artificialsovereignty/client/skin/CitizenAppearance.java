package com.swishhyy.artificialsovereignty.client.skin;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.BoundedLru;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;

/**
 * Citizen skins: the armoured base skin (player layout) recoloured per kingdom and per citizen, held in a bounded
 * client-only GPU texture cache. The plating takes the kingdom's primary colour, the eyes and chest light its
 * secondary colour, and the red and blue accents a per-citizen hue so individuals differ. Kings wear a gold crown.
 * Worn armor and held items are drawn by the renderer's own layers. Call only on the client thread.
 */
public final class CitizenAppearance {
    // shortcut: fixed at the appearance book's size (about 16 MB of 64x64 RGBA); make it adaptive if more than ~1000 managed citizens are ever in view.
    private static final int CACHE_LIMIT = AppearanceBook.ENTRY_LIMIT;
    public static final Identifier BASE = ArtificialSovereignty.id("textures/entity/citizen.png");
    private static final int OPAQUE = 0xff000000;
    private static final int GOLD = 0xffe0b23c;
    private static final int GOLD_SHADOW = 0xffa07a22;
    private static final int STEEL_RED = 0xff8a2e2e;
    /** Typical brightness of the base plating, so tinted plating keeps its light and shade. */
    private static final float PLATING_BRIGHTNESS = 0.62F;
    private static final BoundedLru<Skin, Identifier> CACHE = new BoundedLru<>(CACHE_LIMIT, (skin, id) -> {
        if (!id.equals(BASE)) Minecraft.getInstance().getTextureManager().release(id);
    });
    private static BufferedImage base;

    /** What a texture depends on. Royal skins ignore the citizen so every King of one kingdom shares one texture. */
    public record Skin(UUID citizen, AppearanceRole role, int primary, int secondary) {
        public static Skin of(UUID citizen, AppearanceRole role, int primary, int secondary) {
            return new Skin(role == AppearanceRole.ROYAL ? null : citizen, role, primary, secondary);
        }

        String path() {
            return "generated/" + role.name().toLowerCase(Locale.ROOT) + "_" + (citizen == null ? "" : citizen + "_")
                + Integer.toHexString(primary) + "_" + Integer.toHexString(secondary);
        }
    }

    private CitizenAppearance() {}

    public static Identifier texture(Skin skin) {
        Identifier existing = CACHE.get(skin);
        if (existing != null) return existing;
        Identifier id = ArtificialSovereignty.id(skin.path());
        try {
            BufferedImage image = paint(skin);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", bytes);
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                new Base64TextureProvider2d(Base64.getEncoder().encodeToString(bytes.toByteArray())));
        } catch (IOException exception) {
            ArtificialSovereignty.LOGGER.warn("Could not generate citizen skin {}; using the base skin", id, exception);
            id = BASE;
        }
        CACHE.put(skin, id);
        return id;
    }

    /** Releases every generated texture; used on disconnect and resource reload. */
    public static void clear() {
        CACHE.clear();
        base = null;
    }

    private static BufferedImage paint(Skin skin) throws IOException {
        BufferedImage source = base();
        BufferedImage image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        long seed = skin.citizen() == null ? skin.primary() : skin.citizen().getMostSignificantBits() ^ skin.citizen().getLeastSignificantBits();
        float accentShift = new Random(seed).nextFloat();
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                image.setRGB(x, y, recolor(source.getRGB(x, y), x, y, skin, accentShift));
        if (skin.role() == AppearanceRole.ROYAL) crown(image, skin);
        return image;
    }

    static int recolor(int argb, int x, int y, Skin skin, float accentShift) {
        if ((argb >>> 24) == 0) return argb;
        float[] hsb = Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, null);
        float hue = hsb[0] * 360, saturation = hsb[1], brightness = hsb[2];
        int alpha = argb & OPAQUE;
        boolean eye = brightness > 0.9F && saturation < 0.1F && isFace(x, y);
        if (eye) return skin.secondary() == Palette.NO_COLOR ? argb : alpha | scaled(skin.secondary(), 1.25F);
        boolean plating = saturation < 0.3F && hue >= 30 && hue <= 75 && brightness >= 0.35F;
        if (plating) return skin.primary() == Palette.NO_COLOR ? argb : alpha | scaled(skin.primary(), brightness / PLATING_BRIGHTNESS);
        boolean light = saturation > 0.5F && hue >= 100 && hue <= 140;
        if (light) return skin.secondary() == Palette.NO_COLOR ? argb : alpha | skin.secondary();
        boolean accent = saturation > 0.4F && (hue <= 15 || hue >= 340 || hue >= 190 && hue <= 230);
        if (!accent) return argb;
        return switch (skin.role()) {
            case ROYAL, OFFICER -> alpha | scaled(GOLD, brightness / 0.8F);
            case SOLDIER -> alpha | scaled(STEEL_RED, brightness / 0.6F);
            default -> alpha | (Color.HSBtoRGB((hsb[0] + accentShift) % 1F, saturation, brightness) & 0xffffff);
        };
    }

    /** The front of the head and of the helmet layer, where the eyes are. */
    private static boolean isFace(int x, int y) {
        return y >= 8 && y < 16 && (x >= 8 && x < 16 || x >= 40 && x < 48);
    }

    /**
     * A gold crown on the helmet layer: points along the top row of each side, a band below set with gems in the
     * kingdom's colours, and a gold rim round the top.
     */
    private static void crown(BufferedImage image, Skin skin) {
        int primary = skin.primary() == Palette.NO_COLOR ? 0xffa3243b : OPAQUE | skin.primary();
        int secondary = skin.secondary() == Palette.NO_COLOR ? 0xff2f8f4e : OPAQUE | skin.secondary();
        int[] gems = {secondary, primary, secondary, primary};
        for (int x = 32; x < 64; x++) {
            image.setRGB(x, 8, x % 2 == 0 ? GOLD : 0);
            image.setRGB(x, 9, GOLD);
            image.setRGB(x, 10, GOLD_SHADOW);
        }
        for (int side = 0; side < 4; side++) {
            int x = 32 + side * 8 + 3;
            image.setRGB(x, 9, gems[side]);
            image.setRGB(x + 1, 9, gems[side]);
        }
        for (int i = 0; i < 8; i++) {
            image.setRGB(40 + i, 0, GOLD);
            image.setRGB(40 + i, 7, GOLD);
            image.setRGB(40, i, GOLD);
            image.setRGB(47, i, GOLD);
        }
    }

    private static BufferedImage base() throws IOException {
        if (base != null) return base;
        try (InputStream stream = Minecraft.getInstance().getResourceManager().open(BASE)) {
            BufferedImage read = ImageIO.read(stream);
            if (read == null) throw new IOException("Unreadable " + BASE);
            base = read;
            return base;
        }
    }

    /** The colour scaled by a brightness factor, each channel clamped. */
    private static int scaled(int rgb, float factor) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 255) * factor));
        int g = Math.min(255, Math.round(((rgb >> 8) & 255) * factor));
        int b = Math.min(255, Math.round((rgb & 255) * factor));
        return r << 16 | g << 8 | b;
    }
}
