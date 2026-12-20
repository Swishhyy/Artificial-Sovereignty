package com.swishhyy.artificialsovereignty.construction;

import java.util.List;
import java.util.Map;

/**
 * How a blueprint is turned before placement: mirrored first, then rotated clockwise seen from above,
 * the same order Minecraft uses for structures. North is -z and east is +x.
 * mirror=x flips east and west (negates x); mirror=z flips north and south (negates z).
 */
public record Orientation(int rotation, String mirror) {
    public static final List<Integer> ROTATIONS = List.of(0, 90, 180, 270);
    public static final List<String> MIRRORS = List.of("none", "x", "z");
    /** Declared after the lists the constructor validates against. */
    public static final Orientation NONE = new Orientation(0, "none");
    private static final List<String> CLOCKWISE = List.of("north", "east", "south", "west");
    private static final Map<String, String> MIRROR_X = Map.of("east", "west", "west", "east");
    private static final Map<String, String> MIRROR_Z = Map.of("north", "south", "south", "north");

    public Orientation {
        if (!ROTATIONS.contains(rotation)) throw new IllegalArgumentException("rotation must be one of " + ROTATIONS);
        if (!MIRRORS.contains(mirror)) throw new IllegalArgumentException("mirror must be one of " + MIRRORS);
    }

    /** Parses optional primitive or decision arguments; null means 0 / none. */
    public static Orientation parse(String rotation, String mirror) {
        int degrees;
        try {
            degrees = rotation == null ? 0 : Integer.parseInt(rotation);
        } catch (NumberFormatException notNumber) {
            throw new IllegalArgumentException("rotation must be one of " + ROTATIONS);
        }
        return new Orientation(degrees, mirror == null ? "none" : mirror);
    }

    /** The relative horizontal offset {x, z} after mirroring and rotating. */
    public int[] offset(int x, int z) {
        if (mirror.equals("x")) x = -x;
        if (mirror.equals("z")) z = -z;
        return switch (rotation) {
            case 90 -> new int[] {-z, x};
            case 180 -> new int[] {-x, -z};
            case 270 -> new int[] {z, -x};
            default -> new int[] {x, z};
        };
    }

    /** A horizontal facing name after mirroring and rotating, so stairs and doors turn with the building. */
    public String facing(String direction) {
        if (!CLOCKWISE.contains(direction)) throw new IllegalArgumentException("Unknown horizontal facing " + direction);
        String mirrored = switch (mirror) {
            case "x" -> MIRROR_X.getOrDefault(direction, direction);
            case "z" -> MIRROR_Z.getOrDefault(direction, direction);
            default -> direction;
        };
        return CLOCKWISE.get((CLOCKWISE.indexOf(mirrored) + rotation / 90) % CLOCKWISE.size());
    }
}
