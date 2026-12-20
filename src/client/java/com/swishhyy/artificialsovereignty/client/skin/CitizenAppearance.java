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
import com.swishhyy.artificialsovereignty.identity.ArmorColors;
import com.swishhyy.artificialsovereignty.identity.Outfit;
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
    /**
     * One generated skin per tracked citizen the client knows about, so the visible population fits and
     * textures are not rebuilt every frame. A citizen switching between armed and unarmed, or changing
     * armor, uses another key; the least recently drawn skins are released first.
     */
    // shortcut: fixed at the appearance book's size (about 16 MB of 64x64 RGBA); make it adaptive if more than ~1000 managed villagers are ever in view.
    private static final int CACHE_LIMIT = AppearanceBook.ENTRY_LIMIT;
    /** How strongly the kingdom's primary color pulls each citizen's own cloth color. */
    private static final double KINGDOM_WEIGHT = 0.85;
    private static final int OPAQUE = 0xff000000;
    private static final int GOLD = 0xffd9a93a;
    private static final int GOLD_SHADOW = 0xff9c7420;
    private static final int TRANSPARENT = 0;
    private static final int STEEL = 0xff8d949c;
    private static final int LEATHER = 0xff4a3426;
    private static final int STRAW = 0xffd8c06a;
    private static final int MINER_CAP = 0xff7a6a4a;
    private static final int SEA_BLUE = 0xff3c5a80;
    private static final int CHECK_RED = 0xff8b2e2e;
    private static final int CHECK_DARK = 0xff2a1f1f;
    private static final int DUST = 0xffb8a27a;
    public static final Identifier ROYAL = ArtificialSovereignty.id("textures/entity/king.png");
    private static final BoundedLru<Skin, Identifier> CACHE = new BoundedLru<>(CACHE_LIMIT, (skin, id) -> {
        if (!id.equals(ROYAL)) Minecraft.getInstance().getTextureManager().release(id);
    });

    /** Worn armor colors per slot, ArmorColors.NONE where empty. */
    public record Armor(int head, int chest, int legs, int feet) {
        public static final Armor NONE = new Armor(ArmorColors.NONE, ArmorColors.NONE, ArmorColors.NONE, ArmorColors.NONE);

        String path() {
            return Integer.toHexString(head) + "_" + Integer.toHexString(chest) + "_" + Integer.toHexString(legs) + "_" + Integer.toHexString(feet);
        }
    }

    /** What a texture depends on. Royal skins ignore the citizen so every King of one kingdom shares one texture. */
    public record Skin(UUID citizen, AppearanceRole role, int primary, int secondary, Outfit outfit, Armor armor) {
        public static Skin of(UUID citizen, AppearanceRole role, int primary, int secondary, Outfit outfit, Armor armor) {
            boolean royal = role == AppearanceRole.ROYAL;
            return new Skin(royal ? null : citizen, role, primary, secondary, royal ? Outfit.PLAIN : outfit, armor);
        }

        String path() {
            String colors = Integer.toHexString(primary) + "_" + Integer.toHexString(secondary);
            String role = role().name().toLowerCase(Locale.ROOT);
            return "generated/" + role + "_" + (citizen == null ? "" : citizen + "_") + colors + "_"
                + outfit.name().toLowerCase(Locale.ROOT) + "_" + armor.path();
        }
    }

    private CitizenAppearance() {}

    public static Identifier texture(Skin skin) {
        if (skin.role() == AppearanceRole.ROYAL && skin.primary() == Palette.NO_COLOR && skin.armor().equals(Armor.NONE)) return ROYAL;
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
        // Eyes in the kingdom's secondary colour, so members of one faction share them.
        int eyes = skin.secondary() == Palette.NO_COLOR ? 0xff40554d : Palette.shade(OPAQUE | skin.secondary(), -30);
        image.setRGB(9, 13, eyes);
        image.setRGB(14, 13, eyes);
        rect(image, 8, 10, 16, 11, hair, random);
        for (int y = 24; y < 37; y += 3) image.setRGB(27, y, trim);
        if (skin.role() != AppearanceRole.SOLDIER) outfit(image, skin.outfit(), trim, random);
        int badge = skin.primary() == Palette.NO_COLOR ? GOLD : OPAQUE | skin.primary();
        if (skin.role() == AppearanceRole.COMMONER) insignia(image, 2, 2, trim, badge, random);
        switch (skin.role()) {
            case OFFICER -> {
                officer(image, trim, random);
                insignia(image, 5, 1, GOLD, badge, random);
            }
            case SOLDIER -> {
                soldier(image, skin.primary() == Palette.NO_COLOR ? robe : OPAQUE | skin.primary(), trim, random);
                insignia(image, 2, 2, trim, GOLD, random);
            }
            default -> { }
        }
        armor(image, skin.armor(), random);
        return image;
    }

    /** Work clothes read from the citizen's title; soldiers keep their tabard instead. */
    private static void outfit(BufferedImage image, Outfit outfit, int trim, Random random) {
        switch (outfit) {
            case FARMER -> {
                hat(image, STRAW, random);
                for (int y = 0; y < 12; y++) { front(image, 1, y, LEATHER, random); front(image, 6, y, LEATHER, random); }
            }
            case SMITH -> { for (int y = 3; y < 18; y++) for (int x = 1; x < 7; x++) front(image, x, y, LEATHER, random); }
            case MINER -> {
                hat(image, MINER_CAP, random);
                image.setRGB(11, 8, GOLD);
                image.setRGB(12, 8, GOLD);
            }
            case WOODCUTTER -> { for (int y = 0; y < 10; y++) for (int x = 0; x < 8; x++) front(image, x, y, (x / 2 + y / 2) % 2 == 0 ? CHECK_RED : CHECK_DARK, random); }
            case FISHER -> hat(image, SEA_BLUE, random);
            case BUILDER -> {
                hat(image, DUST, random);
                for (int x = 0; x < 8; x++) front(image, x, 9, LEATHER, random);
                front(image, 2, 10, STEEL, random);
                front(image, 5, 10, STEEL, random);
            }
            case SCHOLAR -> { for (int y = 0; y < 18; y++) { front(image, 3, y, trim, random); front(image, 4, y, trim, random); } }
            case MERCHANT -> {
                for (int step = 0; step < 8; step++) front(image, 7 - step, step + 1, LEATHER, random);
                for (int y = 9; y < 12; y++) for (int x = 0; x < 3; x++) front(image, x, y, LEATHER, random);
            }
            case PLAIN -> { }
        }
    }

    /** A cap over the crown of the head and the top row of every side. */
    private static void hat(BufferedImage image, int color, Random random) {
        rect(image, 8, 0, 16, 8, color, random);
        rect(image, 0, 8, 32, 9, Palette.shade(color, -16), random);
    }

    /** A small badge in the kingdom's colors: a 3x2 field with a contrasting top-centre pixel. */
    private static void insignia(BufferedImage image, int x, int y, int field, int mark, Random random) {
        for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 3; dx++) front(image, x + dx, y + dy, field, random);
        front(image, x + 1, y, mark, random);
    }

    /**
     * Worn armor painted onto the skin: the villager model has no armor layer, so this is how a player sees it.
     * Helmet over the head top, chestplate over the upper front, leggings over the lower robe, boots over the feet.
     */
    private static void armor(BufferedImage image, Armor armor, Random random) {
        if (armor.head() != ArmorColors.NONE) {
            rect(image, 8, 0, 16, 8, armor.head(), random);
            rect(image, 0, 8, 32, 10, Palette.shade(armor.head(), -18), random);
        }
        if (armor.chest() != ArmorColors.NONE) {
            for (int y = 0; y < 10; y++) for (int x = 0; x < 8; x++) front(image, x, y, armor.chest(), random);
        }
        if (armor.legs() != ArmorColors.NONE) for (int y = 10; y < 17; y++) for (int x = 0; x < 8; x++) front(image, x, y, armor.legs(), random);
        if (armor.feet() != ArmorColors.NONE) rect(image, 0, 58, 64, 64, armor.feet(), random);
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
        crown(image, skin);
        if (skin.primary() != Palette.NO_COLOR) sash(image, OPAQUE | skin.primary(), new Random(skin.primary()));
        // A worn helmet is left off so the crown stays visible; the rest of the King's armor is painted.
        Armor body = new Armor(ArmorColors.NONE, skin.armor().chest(), skin.armor().legs(), skin.armor().feet());
        armor(image, body, new Random(skin.primary()));
        return image;
    }

    /**
     * A gold crown set with gems in the kingdom's colours. The head gets a gold band; the slightly larger hat
     * layer gets the band with points along its top edge and a gold rim round an open top, so from above it reads
     * as a ring of battlements. Gem order per side (right, front, left, back): secondary, primary, secondary, primary.
     */
    private static void crown(BufferedImage image, Skin skin) {
        int primary = skin.primary() == Palette.NO_COLOR ? 0xffa3243b : OPAQUE | skin.primary();
        int secondary = skin.secondary() == Palette.NO_COLOR ? 0xff2f8f4e : OPAQUE | skin.secondary();
        int[] gems = {secondary, primary, secondary, primary};
        // Head: a two-row band just under the top edge.
        for (int x = 0; x < 32; x++) {
            image.setRGB(x, 8, GOLD);
            image.setRGB(x, 9, GOLD_SHADOW);
        }
        // Hat layer: open top with a gold rim, points on the top row, a band below with one gem per side.
        for (int y = 0; y < 8; y++) for (int x = 40; x < 48; x++)
            image.setRGB(x, y, y == 0 || y == 7 || x == 40 || x == 47 ? GOLD : TRANSPARENT);
        for (int x = 32; x < 64; x++) {
            image.setRGB(x, 8, x % 2 == 0 ? GOLD : TRANSPARENT);
            image.setRGB(x, 9, GOLD);
            image.setRGB(x, 10, GOLD_SHADOW);
            for (int y = 11; y < 18; y++) image.setRGB(x, y, TRANSPARENT);
        }
        for (int side = 0; side < 4; side++) {
            int x = 32 + side * 8 + 3;
            image.setRGB(x, 9, gems[side]);
            image.setRGB(x + 1, 9, gems[side]);
            image.setRGB(x, 10, Palette.shade(gems[side], -40));
            image.setRGB(x + 1, 10, Palette.shade(gems[side], -40));
        }
    }

    /** A diagonal sash in the kingdom's primary colour across the King's robe. */
    private static void sash(BufferedImage image, int color, Random random) {
        for (int step = 0; step < 8; step++) {
            front(image, step, step + 2, color, random);
            front(image, step, step + 3, Palette.shade(color, -25), random);
        }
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
