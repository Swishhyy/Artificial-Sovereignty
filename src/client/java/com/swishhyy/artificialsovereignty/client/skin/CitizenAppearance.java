package com.swishhyy.artificialsovereignty.client.skin;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Stable per-UUID procedural pixel art, with a bounded client-only GPU texture cache. */
public final class CitizenAppearance {
    private static final int CACHE_LIMIT = 256;
    private static final Map<UUID, Identifier> CACHE = new LinkedHashMap<>(16, .75f, true);
    public static final Identifier ROYAL = ArtificialSovereignty.id("textures/entity/king.png");
    private CitizenAppearance() {}

    public static Identifier texture(UUID uuid) {
        Identifier existing = CACHE.get(uuid);
        if (existing != null) return existing;
        Identifier id = ArtificialSovereignty.id("generated/citizen_" + uuid);
        var manager = Minecraft.getInstance().getTextureManager();
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(generate(uuid), "PNG", bytes);
            manager.registerProvider(id, new Base64TextureProvider2d(Base64.getEncoder().encodeToString(bytes.toByteArray())));
        } catch (IOException exception) {
            return ROYAL;
        }
        CACHE.put(uuid, id);
        if (CACHE.size() > CACHE_LIMIT) {
            var eldest = CACHE.entrySet().iterator().next();
            manager.release(eldest.getValue());
            CACHE.remove(eldest.getKey());
        }
        return id;
    }

    private static BufferedImage generate(UUID uuid) {
        Random random = new Random(uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits());
        int[] complexions = {0xffc78e69, 0xffe2b68b, 0xff9e654d, 0xff794e3c, 0xffb17f5f};
        int[] cloth = {0xff3b646b, 0xff735071, 0xff5e7046, 0xff945847, 0xff8b7449, 0xff485878, 0xff6c625a};
        int skin = complexions[random.nextInt(complexions.length)];
        int robe = cloth[random.nextInt(cloth.length)];
        int trim = color(robe, 32);
        int hair = 0xff372921 + random.nextInt(0x18100a);
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        // Villager model uses a 64×64 UV atlas. Fill each UV island, then add face and garment details.
        rect(image, 0, 0, 32, 20, skin, random);
        rect(image, 24, 0, 32, 8, color(skin, -14), random);
        rect(image, 0, 0, 24, 5, hair, random);
        rect(image, 0, 20, 64, 64, robe, random);
        rect(image, 0, 37, 64, 40, trim, random);
        rect(image, 0, 54, 64, 64, 0xff42372e, random);
        rect(image, 8, 12, 10, 14, 0xfff3e5ce, random);
        rect(image, 14, 12, 16, 14, 0xfff3e5ce, random);
        image.setRGB(9, 13, 0xff40554d);
        image.setRGB(14, 13, 0xff40554d);
        rect(image, 8, 10, 16, 11, hair, random);
        for (int y = 24; y < 37; y += 3) image.setRGB(27, y, trim);
        return image;
    }

    private static void rect(BufferedImage image, int x0, int y0, int x1, int y1, int color, Random random) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++)
            image.setRGB(x, y, color(color, random.nextInt(11) - 5));
    }

    private static int color(int base, int delta) {
        return (base & 0xff000000) | channel((base >> 16) & 255, delta) << 16
            | channel((base >> 8) & 255, delta) << 8 | channel(base & 255, delta);
    }

    private static int channel(int value, int delta) { return Math.max(0, Math.min(255, value + delta)); }
}
