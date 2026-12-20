package com.swishhyy.artificialsovereignty.world.planning;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.planning.LessonsField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;

/** Applies the King's "lessons" field and records each lesson in long-term memory. */
public final class LessonsHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        var learned = LessonsField.lessons(value);
        return () -> {
            var kingdom = context.kingdom();
            if (kingdom.lessons == null) kingdom.lessons = new ArrayList<>();
            LessonsField.keep(kingdom.lessons, learned);
            for (String lesson : learned) context.events().append(context.kingId(), "lesson", lesson);
        };
    }
}
