package com.swishhyy.artificialsovereignty.network;

import java.util.List;
import java.util.Map;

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
            return new Row(text(id), text(title), fields == null ? Map.of() : fields, editable == null ? Map.of() : editable);
        }
    }

    /**
     * The view with absent collections and strings made empty, as a client receives it from JSON.
     *
     * @throws IllegalArgumentException when the page is unknown
     */
    public AdminView normalized() {
        AdminPage.parse(page);
        List<Row> safeRows = rows == null ? List.of() : rows.stream().filter(java.util.Objects::nonNull).map(Row::normalized).toList();
        return new AdminView(page, text(king), text(subject), kingIds == null ? List.of() : kingIds, Math.max(0, offset), Math.max(0, total),
            safeRows, categories == null ? List.of() : categories, settings == null ? Map.of() : settings);
    }

    private static String text(String value) { return value == null ? "" : value; }
}
