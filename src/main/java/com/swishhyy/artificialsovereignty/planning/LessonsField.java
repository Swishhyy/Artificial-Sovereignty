package com.swishhyy.artificialsovereignty.planning;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;

/** "lessons": one-line lessons the King learned, kept and shown at every later review. Minecraft-free. */
public final class LessonsField implements DecisionField {
    public static final String NAME = "lessons";
    public static final int MAX_PER_DECISION = 3;
    public static final int MAX_KEPT = 30;
    public static final int MAX_TEXT = 140;

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "[\"sheep: lure with wheat, keep 4\"] up to " + MAX_PER_DECISION + " one-line lessons, shown every review.";
    }

    @Override public void validate(JsonElement value) {
        lessons(value);
    }

    public static List<String> lessons(JsonElement value) {
        if (!value.isJsonArray() || value.getAsJsonArray().isEmpty() || value.getAsJsonArray().size() > MAX_PER_DECISION)
            throw new IllegalArgumentException("lessons must be a list of 1-" + MAX_PER_DECISION + " short texts");
        List<String> lessons = new ArrayList<>();
        for (JsonElement lesson : value.getAsJsonArray()) {
            if (!JsonRead.isString(lesson) || lesson.getAsString().isBlank() || lesson.getAsString().length() > MAX_TEXT)
                throw new IllegalArgumentException("each lesson needs text of 1-" + MAX_TEXT + " characters");
            lessons.add(lesson.getAsString().replaceAll("\\p{Cntrl}", " ").strip());
        }
        return lessons;
    }

    /** Adds lessons to the kept list, skipping repeats and dropping the oldest past the cap. */
    public static void keep(List<String> kept, List<String> learned) {
        for (String lesson : learned) {
            kept.remove(lesson);
            kept.add(lesson);
        }
        while (kept.size() > MAX_KEPT) kept.removeFirst();
    }
}
