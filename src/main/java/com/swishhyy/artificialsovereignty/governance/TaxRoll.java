package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Days of member tax each member left unpaid. Arrears are a record and an enforceable event; they move
 * no items. A member is assessed only from the day after it was first seen as a member.
 */
public final class TaxRoll {
    public static final int MAX_ARREARS_DAYS = 30;

    private Map<String, Integer> arrears = new LinkedHashMap<>();
    private Map<String, Long> memberSince = new LinkedHashMap<>();
    private long assessedDay = -1;

    /**
     * Once per day: every member who did not pay on the previous day falls one day further behind.
     * Returns the names now in arrears. Players who are no longer members are dropped.
     */
    public List<String> assess(long day, Map<String, String> members, Map<String, Long> paidDay, boolean taxed) {
        if (day <= assessedDay) return List.of();
        assessedDay = day;
        memberSince.keySet().removeIf(name -> !"member".equals(members.get(name)));
        arrears.keySet().removeIf(name -> !"member".equals(members.get(name)));
        List<String> behind = new ArrayList<>();
        for (var entry : members.entrySet()) {
            if (!"member".equals(entry.getValue())) continue;
            long since = memberSince.computeIfAbsent(entry.getKey(), ignored -> day);
            if (!taxed || since >= day - 1 || paidDay.getOrDefault(entry.getKey(), -1L) >= day - 1) continue;
            int owed = arrears.merge(entry.getKey(), 1, (a, b) -> Math.min(MAX_ARREARS_DAYS, a + b));
            if (owed > 0) behind.add(entry.getKey());
        }
        return behind;
    }

    public int arrears(String name) {
        return arrears.getOrDefault(name, 0);
    }

    public void settle(String name) {
        arrears.remove(name);
    }

    public void rename(String from, String to) {
        Integer owed = arrears.remove(from);
        if (owed != null) arrears.put(to, owed);
        Long since = memberSince.remove(from);
        if (since != null) memberSince.put(to, since);
    }

    public String summary() {
        return arrears.isEmpty() ? "" : arrears.toString();
    }
}
