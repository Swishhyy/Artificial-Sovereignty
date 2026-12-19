package com.swishhyy.artificialsovereignty.world.navigation;

import java.util.Map;

/** Bounded argument parsing for the navigation primitives, with messages the King can act on. */
final class NavigationArguments {
    private NavigationArguments() {}

    static int bounded(Map<String, String> arguments, String name, int fallback, int min, int max) {
        int value;
        try {
            value = arguments.containsKey(name) ? Integer.parseInt(arguments.get(name).strip()) : fallback;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " must be a whole number " + min + "-" + max);
        }
        if (value < min || value > max) throw new IllegalArgumentException(name + " must be " + min + "-" + max);
        return value;
    }
}
