package com.swishhyy.artificialsovereignty.military;

import java.util.Arrays;
import java.util.Locale;

/**
 * Where each follower stands relative to its leader (or around a held point). Offsets are in blocks:
 * {@code right} along the leader's right hand, {@code back} behind its facing. Minecraft-free.
 */
public record Formation(String shape, int spacing) {
    public static final int MIN_SPACING = 1;
    public static final int MAX_SPACING = 6;
    public static final int DEFAULT_SPACING = 2;

    public enum Shape { LINE, COLUMN, WEDGE, CIRCLE;
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Offset(double right, double back) {}

    public static Shape shape(String id) {
        return Arrays.stream(Shape.values()).filter(shape -> shape.id().equals(id)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("formation shape must be one of "
                + Arrays.stream(Shape.values()).map(Shape::id).toList()));
    }

    /** Slot of follower {@code index} (0-based) among {@code followers}; circles ring the leader or held point. */
    public Offset slot(int index, int followers) {
        if (index < 0 || index >= followers) throw new IllegalArgumentException("slot index out of range");
        return switch (shape(shape)) {
            case COLUMN -> new Offset(0, spacing * (index + 1.0));
            case LINE -> new Offset((index - (followers - 1) / 2.0) * spacing, spacing);
            case WEDGE -> {
                int rank = index / 2 + 1;
                yield new Offset((index % 2 == 0 ? -1 : 1) * rank * spacing, rank * spacing);
            }
            case CIRCLE -> {
                double radius = Math.max(spacing, spacing * followers / (2 * Math.PI));
                double angle = 2 * Math.PI * index / followers;
                yield new Offset(radius * Math.sin(angle), radius * Math.cos(angle));
            }
        };
    }
}
