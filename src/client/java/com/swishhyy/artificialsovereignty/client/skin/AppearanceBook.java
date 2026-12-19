package com.swishhyy.artificialsovereignty.client.skin;

import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.BoundedLru;
import com.swishhyy.artificialsovereignty.identity.Outfit;
import com.swishhyy.artificialsovereignty.network.AppearanceDetailPayload;
import com.swishhyy.artificialsovereignty.network.AppearancePayload;
import java.util.UUID;

/** Client-thread record of the appearance data the server sent for tracked managed villagers. */
public final class AppearanceBook {
    /** Far above how many villagers a client tracks at once; stale entries of unloaded villagers age out. */
    private static final int ENTRY_LIMIT = 1024;
    private static final BoundedLru<UUID, Entry> ENTRIES = new BoundedLru<>(ENTRY_LIMIT, (uuid, entry) -> {});
    private static final BoundedLru<UUID, Outfit> OUTFITS = new BoundedLru<>(ENTRY_LIMIT, (uuid, outfit) -> {});

    public record Entry(AppearanceRole role, int primary, int secondary) {}

    private AppearanceBook() {}

    public static void accept(AppearancePayload payload) {
        AppearanceRole role = AppearanceRole.byOrdinal(payload.role());
        if (role == null) return;
        if (role == AppearanceRole.NONE) {
            ENTRIES.remove(payload.entity());
            OUTFITS.remove(payload.entity());
        } else ENTRIES.put(payload.entity(), new Entry(role, payload.primary(), payload.secondary()));
    }

    public static void accept(AppearanceDetailPayload payload) {
        Outfit outfit = Outfit.byOrdinal(payload.outfit());
        if (outfit != null) OUTFITS.put(payload.entity(), outfit);
    }

    /** PLAIN until the server says otherwise. */
    public static Outfit outfit(UUID entity) {
        return OUTFITS.getOrDefault(entity, Outfit.PLAIN);
    }

    public static Entry get(UUID entity) {
        return ENTRIES.get(entity);
    }

    public static void clear() {
        ENTRIES.clear();
        OUTFITS.clear();
    }
}
