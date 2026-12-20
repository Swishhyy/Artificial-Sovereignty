package com.swishhyy.artificialsovereignty.world.housing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.Set;

/** "alarm": raise or clear the kingdom-wide alarm that citizens read with check_condition condition=alarm. Minecraft-free. */
public final class AlarmField implements DecisionField {
    public static final String NAME = "alarm";
    public static final int MAX_MINUTES = 20;
    public static final int MAX_REASON = 120;
    private static final Set<String> KEYS = Set.of("reason", "minutes", "clear");

    /** A validated alarm order: clear, or raise for some minutes with a reason. */
    public record Order(boolean clear, String reason, int minutes) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"reason\":\"raiders to the east\",\"minutes\":5} raises the kingdom alarm for 1-" + MAX_MINUTES
            + " minutes; {\"clear\":true} lowers it.\n  Citizens see it with check_condition condition=alarm (e.g. travel place=<your shelter>)."
            + " Citizens can also raise it with the alarm primitive.";
    }

    @Override public void validate(JsonElement value) {
        order(value);
    }

    public static Order order(JsonElement value) {
        JsonObject alarm = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(alarm, KEYS, NAME);
        if (alarm.has("clear")) {
            if (alarm.size() != 1 || !alarm.get("clear").isJsonPrimitive() || !alarm.get("clear").getAsJsonPrimitive().isBoolean()
                || !alarm.get("clear").getAsBoolean()) throw new IllegalArgumentException("alarm clear must be {\"clear\":true} alone");
            return new Order(true, "", 0);
        }
        if (!JsonRead.isString(alarm.get("reason")) || alarm.get("reason").getAsString().isBlank()
            || alarm.get("reason").getAsString().length() > MAX_REASON)
            throw new IllegalArgumentException("alarm needs a reason of 1-" + MAX_REASON + " characters");
        int minutes = alarm.has("minutes") ? JsonRead.integer(alarm.get("minutes"), NAME + ".minutes", 1, MAX_MINUTES) : 5;
        return new Order(false, plain(alarm.get("reason").getAsString()), minutes);
    }

    /** Untrusted text with control characters replaced, so it cannot forge lines in the King's observation. */
    public static String plain(String text) {
        return text.replaceAll("\\p{Cntrl}", " ").strip();
    }
}
