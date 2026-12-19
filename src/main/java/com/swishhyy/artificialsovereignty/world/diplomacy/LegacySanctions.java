package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.world.KingdomState;

/** Moves the embargo list of older saves into diplomatic sanctions, the one list trade and contracts check. */
public final class LegacySanctions {
    private LegacySanctions() {}

    public static void migrate(String kingId, KingdomState kingdom) {
        if (kingdom.economy == null || kingdom.economy.embargo == null) return;
        int dropped = kingdom.relations().foreign().adopt(kingdom.economy.embargo);
        if (dropped > 0)
            ArtificialSovereignty.LOGGER.warn("Kingdom {}: {} old embargo entries did not fit the {}-sanction limit and were dropped",
                kingId, dropped, com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs.MAX_SANCTIONS);
        kingdom.economy.embargo = null;
    }
}
