package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/** The order a builder takes a project's open positions in. */
final class BuildOrder {
    private BuildOrder() {}

    /**
     * Positions whose item the builder already carries first, so a full load is placed instead of failing on a
     * material it lacks; within each group the lowest layer first, so floors and walls go up before what rests on them.
     * {@code carries} is asked once per item.
     */
    static Comparator<Target> carriedFirst(Predicate<String> carries) {
        Map<String, Boolean> carried = new HashMap<>();
        return Comparator.<Target, Boolean>comparing(target -> !carried.computeIfAbsent(target.item(), carries::test))
            .thenComparingInt(Target::y).thenComparingInt(Target::index);
    }
}
