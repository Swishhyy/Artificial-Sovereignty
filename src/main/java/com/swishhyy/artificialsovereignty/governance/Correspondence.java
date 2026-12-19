package com.swishhyy.artificialsovereignty.governance;

import java.util.List;

/** Keep the saved inbox append-only while a sovereign is thinking. */
public final class Correspondence {
    private Correspondence() {}

    public static List<String> batch(List<String> inbox) {
        int remaining = 2000;
        int end = 0;
        for (String message : inbox) {
            remaining -= message.length() + 2;
            if (remaining < 0) break;
            end++;
        }
        return List.copyOf(inbox.subList(0, end));
    }

    public static void acknowledge(List<String> inbox, List<String> sent) {
        if (inbox.size() < sent.size()) return;
        var prefix = inbox.subList(0, sent.size());
        if (prefix.equals(sent)) prefix.clear();
    }
}
