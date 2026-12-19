package com.swishhyy.artificialsovereignty.client.skin;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.Locale;
import javax.imageio.ImageIO;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.BoundedLru;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;
import java.util.Random;
import java.util.UUID;

/**
 * Stable per-UUID procedural pixel art tinted with kingdom colors, with officer, soldier and royal
 * variants, held in a bounded client-only GPU texture cache. Call only on the client thread.
 */
public final class CitizenAppearance {
    private static final int CACHE_LIMIT = 256;
    /** How strongly the kingdom's primary color pulls each citizen's own cloth color. */
    private static final double KINGDOM_WEIGHT = 0.65;
    private static final int OPAQUE = 0xff000000;
    private static final int GOLD = 0xffd9a93a;
    private static final int RUBY = 0xffa3243b;
    private static final int STEEL = 0xff8d949c;
    private static final int LEATHER = 0xff4a3426;
    public static final Identifier ROYAL = ArtificialSovereignty.id("textures/entity/king.png");
    private static final BoundedLru<Skin, Identifier> CACHE = new BoundedLru<>(CACHE_LIMIT, (skin, id) -> {
        if (!id.equals(ROYAL)) Minecraft.getInstance().getTextureManager().release(id);
    });

    /** What a texture depends on. Royal skins ignore the citizen so every King of one kingdom shares one texture. */
    public record Skin(UUID citizen, AppearanceRole role, int primary, int secondary) {
        public static Skin of(UUID citizen, AppearanceRole role, int primary, int secondary) {
            return new Skin(role == AppearanceRole.ROYAL ? null : citizen, role, primary, secondary);
        }

        String path() {
            String colors = Integer.toHexString(primary) + "_" + Integer.toHexString(secondary);
            String role = role().name().toLowerCase(Locale.ROOT);
            return "generated/" + role + "_" + (citizen == null ? "" : citizen + "_") + colors;
        }
    }

    private CitizenAppearance() {}

    public static Identifier texture(Skin skin) {
        if (skin.role() == AppearanceRole.ROYAL && skin.primary() == Palette.NO_COLOR) return ROYAL;
        Identifier existing = CACHE.get(skin);
        if (existing != null) return existing;
        Identifier id = ArtificialSovereignty.id(skin.path());
        try {
            BufferedImage image = skin.role() == AppearanceRole.ROYAL ? crowned(skin) : citizen(skin);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", bytes);
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                new Base64TextureProvider2d(Base64.getEncoder().encodeToString(bytes.toByteArray())));
        } catch (IOException exception) {
            ArtificialSovereignty.LOGGER.warn("Could not generate citizen skin {}; using the royal texture", id, exception);
            id = ROYAL;
        }
        CACHE.put(skin, id);
        return id;
    }

    /** Releases every generated texture; used on disconnect and resource reload. */
    public static void clear() {
        CACHE.clear();
    }

    private static BufferedImage citizen(Skin skin) {
        UUID uuid = skin.citizen();
        Random random = new Random(uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits());
        int[] complexions = {0xffc78e69, 0xffe2b68b, 0xff9e654d, 0xff794e3c, 0xffb17f5f};
        int[] cloth = {0xff3b646b, 0xff735071, 0xff5e7046, 0xff945847, 0xff8b7449, 0xff485878, 0xff6c625a};
        int complexion = complexions[random.nextInt(complexions.length)];
        int robe = Palette.clothing(cloth[random.nextInt(cloth.length)], skin.primary(), KINGDOM_WEIGHT);
        int hair = 0xff372921 + random.nextInt(0x18100a);
        int trim = skin.secondary() == Palette.NO_COLOR ? Palette.shade(robe, 32) : OPAQUE | skin.secondary();
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        // Villager model uses a 64×64 UV atlas. Fill each UV island, then add face and garment details.
        rect(image, 0, 0, 32, 20, complexion, random);
        rect(image, 24, 0, 32, 8, Palette.shade(complexion, -14), random);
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
        switch (skin.role()) {
            case OFFICER -> officer(image, trim, random);
            case SOLDIER -> soldier(image, skin.primary() == Palette.NO_COLOR ? robe : OPAQUE | skin.primary(), trim, random);
            default -> { }
        }
        return image;
    }

    /** A collar and diagonal sash in the secondary color. */
    private static void officer(BufferedImage image, int trim, Random random) {
        for (int x = 0; x < 8; x++) front(image, x, 0, trim, random);
        for (int step = 0; step < 8; step++) {
            front(image, step, step + 1, trim, random);
            if (step < 7) front(image, step + 1, step + 1, trim, random);
        }
    }

    /** A steel helmet, a tabard in the primary color edged with the secondary, and a leather belt. */
    private static void soldier(BufferedImage image, int tabard, int trim, Random random) {
        rect(image, 8, 0, 16, 8, STEEL, random);
        rect(image, 0, 8, 32, 11, Palette.shade(STEEL, -18), random);
        for (int y = 0; y < 12; y++) for (int x = 2; x < 6; x++)
            front(image, x, y, x == 2 || x == 5 ? trim : tabard, random);
        for (int x = 0; x < 8; x++) front(image, x, 8, LEATHER, random);
    }

    /** The existing royal texture with a crown in the kingdom's primary color and a secondary-colored gem. */
    private static BufferedImage crowned(Skin skin) throws IOException {
        BufferedImage image;
        try (InputStream stream = Minecraft.getInstance().getResourceManager().open(ROYAL)) {
            BufferedImage source = ImageIO.read(stream);
            if (source == null) throw new IOException("Unreadable " + ROYAL);
            image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
            image.getGraphics().drawImage(source, 0, 0, null);
        }
        int crown = OPAQUE | skin.primary();
        int gem = skin.secondary() == Palette.NO_COLOR ? RUBY : OPAQUE | skin.secondary();
        if (crown == gem) gem = GOLD;
        Random random = new Random(skin.primary());
        // Paint the head and its slightly larger hat layer, so the crown shows whether or not the hat is drawn.
        for (int origin : new int[] {0, 32}) {
            for (int x = origin; x < origin + 32; x++) {
                if (x % 2 == 0) image.setRGB(x, 8, Palette.shade(crown, random.nextInt(11) - 5));
                image.setRGB(x, 9, Palette.shade(crown, random.nextInt(11) - 5));
            }
            image.setRGB(origin + 11, 9, gem);
            image.setRGB(origin + 12, 9, gem);
        }
        return image;
    }

    /** One pixel at (x, y) of both the body's and the jacket's front faces, which overlap on the model. */
    private static void front(BufferedImage image, int x, int y, int color, Random random) {
        int shaded = Palette.shade(color, random.nextInt(7) - 3);
        if (y < 12) image.setRGB(22 + x, 26 + y, shaded);
        image.setRGB(6 + x, 44 + y, shaded);
    }

    private static void rect(BufferedImage image, int x0, int y0, int x1, int y1, int color, Random random) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++)
            image.setRGB(x, y, Palette.shade(color, random.nextInt(11) - 5));
    }
}
