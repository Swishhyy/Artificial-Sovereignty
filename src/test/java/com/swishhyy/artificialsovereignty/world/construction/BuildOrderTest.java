package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.BlockReservations;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BuildOrderTest {
    private static Target target(int index, int y, String item) {
        return new Target(index, 0, y, 0, item, null);
    }

    @Test void carriedMaterialComesFirstThenLowestLayer() {
        List<Target> open = new ArrayList<>(List.of(target(0, 0, "glass"), target(1, 1, "oak_planks"),
            target(2, 0, "oak_planks"), target(3, 0, "glass")));
        open.sort(BuildOrder.carriedFirst("oak_planks"::equals));
        assertEquals(List.of(2, 1, 0, 3), open.stream().map(Target::index).toList());
    }

    @Test void aBuilderWithAFullLoadReservesAPositionItCanPlace() {
        List<Target> open = new ArrayList<>(List.of(target(0, 0, "glass"), target(1, 0, "oak_planks")));
        open.sort(BuildOrder.carriedFirst("oak_planks"::equals));
        BlockReservations reservations = new BlockReservations();
        assertEquals(1, reservations.reserve("builder", open.stream().map(Target::index).toList(), 0));
    }

    @Test void withoutCarriedMaterialTheLayerOrderIsKept() {
        List<Target> open = new ArrayList<>(List.of(target(5, 2, "glass"), target(4, 0, "stone"), target(3, 0, "glass")));
        open.sort(BuildOrder.carriedFirst(item -> false));
        assertEquals(List.of(3, 4, 5), open.stream().map(Target::index).toList());
    }
}
