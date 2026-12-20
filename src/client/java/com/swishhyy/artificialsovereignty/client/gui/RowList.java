package com.swishhyy.artificialsovereignty.client.gui;

import com.swishhyy.artificialsovereignty.chat.MessageTone;
import com.swishhyy.artificialsovereignty.network.AdminView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

/**
 * A scrollable block of panel rows inside a fixed rectangle. Each line is cut to the rectangle's
 * width; a cut line shows its full text as a tooltip, and clicking a line selects its row.
 */
public final class RowList {
    public static final int LINE_HEIGHT = 11;
    private static final int TITLE_COLOR = 0xFFFFE080;
    private static final int FIELD_COLOR = 0xFFE0E0E0;
    private static final int SCROLLBAR_WIDTH = 3;
    private static final int SCROLLBAR_COLOR = 0x80FFFFFF;
    private static final int TOOLTIP_WIDTH = 240;
    private static final String INDENT = "  ";
    private static final int BACKDROP_COLOR = 0xC0101010;
    private static final int STRIPE_COLOR = 0x18FFFFFF;

    private record Line(String text, int row, int color) {}

    private final List<Line> lines = new ArrayList<>();
    private final List<String> details = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private int x, y, width, height, scroll;

    public void layout(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = Math.max(LINE_HEIGHT, height);
        scrollBy(0);
    }

    public void show(List<AdminView.Row> rows) {
        show(rows, null);
    }

    /** Rows as titled entries of "Label: value" lines; with a font, long values wrap instead of being cut. */
    public void show(List<AdminView.Row> rows, Font font) {
        clearRows();
        for (AdminView.Row row : rows) {
            StringBuilder detail = new StringBuilder(row.title());
            int index = details.size();
            lines.add(new Line(row.title(), index, TITLE_COLOR));
            for (Map<String, String> group : List.of(row.fields(), row.editable())) {
                for (var field : group.entrySet()) {
                    String text = label(field.getKey()) + ": " + field.getValue();
                    detail.append('\n').append(text);
                    int color = teleport(text) == null ? FIELD_COLOR : POSITION_COLOR;
                    if (font == null) {
                        lines.add(new Line(INDENT + text, index, color));
                        continue;
                    }
                    int wrapWidth = Math.max(1, textWidth() - font.width(INDENT + INDENT));
                    boolean first = true;
                    for (FormattedText part : font.splitIgnoringLanguage(Component.literal(text), wrapWidth)) {
                        lines.add(new Line((first ? INDENT : INDENT + INDENT) + part.getString(Integer.MAX_VALUE), index, color));
                        first = false;
                    }
                }
            }
            details.add(detail.toString());
            ids.add(row.id());
        }
        scrollBy(0);
    }

    /**
     * Journal rows as a console: one entry per event ({@code D<day> category: summary}), wrapped to the
     * width and colored by its {@link MessageTone}. Clicking an entry opens its full text.
     */
    public void showConsole(List<AdminView.Row> rows, Font font) {
        clearRows();
        int wrapWidth = Math.max(1, textWidth() - font.width(INDENT));
        for (AdminView.Row row : rows) {
            int index = details.size();
            String day = row.fields().getOrDefault("day", "?");
            String importance = row.fields().getOrDefault("importance", "");
            String event = row.fields().getOrDefault("event", "");
            int color = MessageTone.of(row.title(), importance).argb();
            String label = com.swishhyy.artificialsovereignty.world.admin.JournalText.label(row.title());
            String brief = com.swishhyy.artificialsovereignty.world.admin.JournalText.brief(event);
            lines.add(new Line("Day " + day + "  " + label, index, color));
            for (FormattedText part : font.splitIgnoringLanguage(Component.literal(brief), wrapWidth)) {
                String text = part.getString(Integer.MAX_VALUE); // the argument is a length limit; wrapping already bounded it
                lines.add(new Line(INDENT + text, index, FIELD_COLOR));
            }
            details.add(label + " (day " + day + (importance.isEmpty() ? "" : ", " + importance) + ", " + row.title() + ")\n" + event);
            ids.add(row.id());
        }
        scrollBy(0);
    }

    /** "deathPolicy" and "server MSPT" read as "Death policy" and "Server MSPT". */
    static String label(String key) {
        if (key == null || key.isEmpty()) return "";
        String spaced = key.replaceAll("([a-z])([A-Z])", "$1 $2");
        StringBuilder text = new StringBuilder(spaced.length());
        for (String word : spaced.split(" ")) {
            if (!text.isEmpty()) text.append(' ');
            boolean acronym = word.length() > 1 && word.equals(word.toUpperCase(java.util.Locale.ROOT));
            text.append(acronym || text.isEmpty() ? word : word.toLowerCase(java.util.Locale.ROOT));
        }
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** "x, y, z" optionally followed by a dimension, as the panel prints positions. */
    private static final java.util.regex.Pattern POSITION =
        java.util.regex.Pattern.compile("(-?\\d+), (-?\\d+), (-?\\d+)(?: ([a-z0-9_.-]+:[a-z0-9_./-]+))?");
    private static final int POSITION_COLOR = 0xFF7FD8FF;

    /** The teleport command for a position in the text, or null: plain /tp in the overworld, execute in elsewhere. */
    static String teleport(String text) {
        var match = POSITION.matcher(text);
        if (!match.find()) return null;
        String coords = match.group(1) + " " + match.group(2) + " " + match.group(3);
        String dimension = match.group(4);
        return dimension == null || dimension.equals("minecraft:overworld") ? "/tp " + coords
            : "/execute in " + dimension + " run tp @s " + coords;
    }

    /** The teleport command for the position on the line under the mouse, or null. */
    public String teleportAt(double mouseX, double mouseY) {
        Line line = lineAt(mouseX, mouseY);
        return line == null ? null : teleport(line.text());
    }

    public void message(String text) {
        clearRows();
        lines.add(new Line(text, -1, FIELD_COLOR));
        scroll = 0;
    }

    public void scrollToTop() { scroll = 0; }

    private void clearRows() {
        lines.clear();
        details.clear();
        ids.clear();
    }

    private int textWidth() { return width - SCROLLBAR_WIDTH - 2; }

    public void scrollBy(int lineDelta) {
        scroll = Math.max(0, Math.min(Math.max(0, lines.size() - visibleLines()), scroll + lineDelta));
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Full text of the row under the mouse, or null. */
    public String detailAt(double mouseX, double mouseY) {
        Line line = lineAt(mouseX, mouseY);
        return line == null || line.row() < 0 ? null : details.get(line.row());
    }

    /** ID of the row under the mouse, or null. */
    public String idAt(double mouseX, double mouseY) {
        Line line = lineAt(mouseX, mouseY);
        return line == null || line.row() < 0 ? null : ids.get(line.row());
    }

    public void extract(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
        int textWidth = textWidth();
        // A dark backing so text never sits directly on the blurred world, and a stripe on every other entry.
        graphics.fill(x - 4, y - 3, x + width + 2, y + height + 1, BACKDROP_COLOR);
        for (int i = 0; i < visibleLines() && scroll + i < lines.size(); i++) {
            Line line = lines.get(scroll + i);
            if (line.row() >= 0 && line.row() % 2 == 1)
                graphics.fill(x - 4, y + i * LINE_HEIGHT - 1, x + width + 2, y + (i + 1) * LINE_HEIGHT - 1, STRIPE_COLOR);
            graphics.text(font, font.plainSubstrByWidth(line.text(), textWidth), x, y + i * LINE_HEIGHT, line.color());
        }
        Line hovered = lineAt(mouseX, mouseY);
        if (hovered != null && teleport(hovered.text()) != null)
            graphics.setTooltipForNextFrame(font, font.split(Component.literal("Click to put " + teleport(hovered.text())
                + " in your chat box"), TOOLTIP_WIDTH), mouseX, mouseY);
        else if (hovered != null && font.width(hovered.text()) > textWidth)
            graphics.setTooltipForNextFrame(font, font.split(Component.literal(hovered.text().strip()), TOOLTIP_WIDTH), mouseX, mouseY);
        if (lines.size() > visibleLines()) {
            int thumb = Math.max(LINE_HEIGHT, height * visibleLines() / lines.size());
            int top = y + (height - thumb) * scroll / Math.max(1, lines.size() - visibleLines());
            graphics.fill(x + width - SCROLLBAR_WIDTH, top, x + width, top + thumb, SCROLLBAR_COLOR);
        }
    }

    private int visibleLines() { return Math.max(1, height / LINE_HEIGHT); }

    private Line lineAt(double mouseX, double mouseY) {
        if (!contains(mouseX, mouseY)) return null;
        int index = scroll + (int) ((mouseY - y) / LINE_HEIGHT);
        return index < lines.size() && index - scroll < visibleLines() ? lines.get(index) : null;
    }
}
