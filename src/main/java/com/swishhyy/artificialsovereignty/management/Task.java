package com.swishhyy.artificialsovereignty.management;

import java.util.List;
import java.util.Map;

/** One King-authored task. The specification fields come from the King; status fields from the runtime. */
public final class Task {
    public String id;
    public String description;
    public String department;
    public int priority;
    public Map<String, Integer> requires = Map.of();
    public List<String> dependsOn = List.of();
    public Long deadlineDay;
    public String assignee;
    public String template;
    public Map<String, String> args = Map.of();
    public TaskStatus status = TaskStatus.OPEN;
    public String claimant;
    public String note;
    public Long closedDay;

    public boolean overdue(long day) {
        return !status.closed() && deadlineDay != null && deadlineDay < day;
    }
}
