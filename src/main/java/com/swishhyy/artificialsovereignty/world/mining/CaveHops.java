package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import java.util.List;

/** Picks the next standing spot of a cave walk: the open spot farthest from everywhere already visited. Minecraft-free. */
public final class CaveHops {
    private CaveHops() {}

    /**
     * Candidate whose nearest visited spot is farthest away, at least {@code minHop} blocks from all of
     * them; ties go to the deeper spot. Null when every candidate is near somewhere already visited.
     */
    public static Cell choose(List<Cell> candidates, List<Cell> visited, int minHop) {
        Cell best = null;
        long bestNovelty = (long) minHop * minHop - 1;
        for (Cell candidate : candidates) {
            long novelty = Long.MAX_VALUE;
            for (Cell seen : visited) novelty = Math.min(novelty, distanceSquared(candidate, seen));
            if (novelty > bestNovelty || (novelty == bestNovelty && best != null && candidate.y() < best.y())) {
                bestNovelty = novelty;
                best = candidate;
            }
        }
        return best;
    }

    static long distanceSquared(Cell a, Cell b) {
        long dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }
}
