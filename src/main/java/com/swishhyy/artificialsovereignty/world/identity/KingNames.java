package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.PersonalNames;
import com.swishhyy.artificialsovereignty.world.KingdomState;

/** The reigning King's personal name: the one it gave itself through citizenNames "king", else its default. */
public final class KingNames {
    private KingNames() {}

    public static String of(KingdomState state) {
        return PersonalNames.of(state.kingUuid, state.kingBehavior == null ? null : state.kingBehavior.givenName);
    }
}
