package com.swishhyy.artificialsovereignty.world.admin;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.network.AdminView;
import java.util.List;
import java.util.Map;

/** Paging and the network size bound for panel views. */
public final class AdminPages {
    /** Below the 32767-character limit of the snapshot payload, leaving room for encoding. */
    public static final int MAX_JSON_CHARS = 30_000;
    private static final Gson GSON = new Gson();

    private AdminPages() {}

    /** The rows from {@code offset}, at most {@code size}; an offset past the end yields no rows. */
    public static <T> List<T> slice(List<T> all, int offset, int size) {
        int from = Math.min(Math.max(0, offset), all.size());
        return List.copyOf(all.subList(from, Math.min(all.size(), from + size)));
    }

    /**
     * Serializes the view, dropping trailing rows until it fits {@link #MAX_JSON_CHARS}. The client
     * pages on from {@code offset + rows.size()}, so dropped rows stay reachable.
     */
    public static String toJson(AdminView view) {
        List<AdminView.Row> rows = view.rows();
        String json = GSON.toJson(view);
        while (json.length() > MAX_JSON_CHARS && !rows.isEmpty()) {
            rows = rows.subList(0, rows.size() - 1);
            json = GSON.toJson(withRows(view, rows, view.settings()));
        }
        // Settings are bounded scalars, but never let them push the payload over the codec limit.
        if (json.length() > MAX_JSON_CHARS) json = GSON.toJson(withRows(view, rows, Map.of()));
        return json;
    }

    private static AdminView withRows(AdminView view, List<AdminView.Row> rows, Map<String, Map<String, String>> settings) {
        return new AdminView(view.page(), view.king(), view.subject(), view.kingIds(), view.offset(), view.total(), rows, view.categories(), settings);
    }
}
