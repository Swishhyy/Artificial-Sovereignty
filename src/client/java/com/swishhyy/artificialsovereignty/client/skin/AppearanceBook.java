package com.swishhyy.artificialsovereignty.client.skin;

import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.BoundedLru;
import com.swishhyy.artificialsovereignty.network.AppearancePayload;
import java.util.UUID;

/** Client-thread record of the appearance data the server sent for tracked managed villagers. */
public final class AppearanceBook {
    /** Far above how many villagers a client tracks at once; stale entries of unloaded villagers age out. */
    private static final int ENTRY_LIMIT = 1024;
    private static final BoundedLru<UUID, Entry> ENTRIES = new BoundedLru<>(ENTRY_LIMIT, (uuid, entry) -> {});

    public record Entry(AppearanceRole role, int primary, int secondary) {}

    private AppearanceBook() {}

    public static void accept(AppearancePayload payload) {
        AppearanceRole role = AppearanceRole.byOrdinal(payload.role());
        if (role == null) return;
        if (role == AppearanceRole.NONE) ENTRIES.remove(payload.entity());
        else ENTRIES.put(payload.entity(), new Entry(role, payload.primary(), payload.secondary()));
    }

    public static Entry get(UUID entity) {
        return ENTRIES.get(entity);
    }

    public static void clear() {
        ENTRIES.clear();
    }
}
