package com.swishhyy.artificialsovereignty.network;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One redacted, size-bounded page of the operator panel. Never includes API keys, environment
 * variable names or values, or CLI executables and arguments.
 *
 * @param page       wire name of the {@link AdminPage} this view answers
 * @param king       King the page is scoped to (citizens, templates, journal), or empty
 * @param subject    row the page is narrowed to (a template's graph, a citizen's journal), or empty
 * @param kingIds    configured King IDs, for the client's King selector
 * @param offset     index of the first row within the full list
 * @param total      size of the full list before paging
 * @param rows       the rows of this page; the next page starts at {@code offset + rows.size()}
 * @param categories journal categories known for the King (journal page only)
 * @param settings   editable global settings by scope (settings page only)
 */
public record AdminView(String page, String king, String subject, List<String> kingIds, int offset, int total, List<Row> rows,
                        List<String> categories, Map<String, Map<String, String>> settings) {
    /** A labelled record; {@code editable} holds values an operator may change through server commands. */
    public record Row(String id, String title, Map<String, String> fields, Map<String, String> editable) {
        private Row normalized() {
            return new Row(text(id), text(title), texts(fields), texts(editable));
        }
    }

    /**
     * The view with absent collections and strings made empty and null list elements, map keys and
     * rows dropped (null map values become empty), as a client receives it from JSON.
     *
     * @throws IllegalArgumentException when the page is unknown
     */
    public AdminView normalized() {
        AdminPage.parse(page);
        List<Row> safeRows = rows == null ? List.of() : rows.stream().filter(Objects::nonNull).map(Row::normalized).toList();
        var safeSettings = new LinkedHashMap<String, Map<String, String>>();
        if (settings != null) settings.forEach((scope, values) -> { if (scope != null) safeSettings.put(scope, texts(values)); });
        return new AdminView(page, text(king), text(subject), texts(kingIds), Math.max(0, offset), Math.max(0, total),
            safeRows, texts(categories), safeSettings);
    }

    private static String text(String value) { return value == null ? "" : value; }

    private static List<String> texts(List<String> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    private static Map<String, String> texts(Map<String, String> values) {
        var safe = new LinkedHashMap<String, String>();
        if (values != null) values.forEach((key, value) -> { if (key != null) safe.put(key, text(value)); });
        return safe;
    }
}
