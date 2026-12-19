package com.swishhyy.artificialsovereignty.management;

import java.util.ArrayList;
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
    /** Workers who may hold the task together; null means one. */
    public Integer slots;
    /** Registered storage whose items the claimant reserves for {@link #requires}; null means no reservation. */
    public String reserve;
    public TaskStatus status = TaskStatus.OPEN;
    /** First holder; with several slots, later holders are in {@link #crew}. */
    public String claimant;
    public List<String> crew;
    /** Crew members who already finished their part of a group task; they cannot claim it again. */
    public List<String> finishedBy;
    /** Required items the storage could not reserve at the last claim. */
    public Map<String, Integer> unmet;
    /** Citizen the storage reservation is currently held for, so it can be dropped when the claim ends. */
    public String reservedBy;
    public String note;
    public Long closedDay;

    public boolean overdue(long day) {
        return !status.closed() && deadlineDay != null && deadlineDay < day;
    }

    public int slots() {
        return slots == null ? 1 : slots;
    }

    public boolean heldBy(String citizen) {
        return status == TaskStatus.CLAIMED && (citizen.equals(claimant) || crew != null && crew.contains(citizen));
    }

    /** Current holders, first claimant first. */
    public List<String> holders() {
        List<String> holders = new ArrayList<>();
        if (claimant != null) holders.add(claimant);
        if (crew != null) holders.addAll(crew);
        return holders;
    }

    /** True when an open task, or a claimed group task with a free slot, may take this citizen. */
    public boolean admits(String citizen) {
        if (status == TaskStatus.OPEN) return true;
        return status == TaskStatus.CLAIMED && holders().size() < slots() && !holders().contains(citizen)
            && (finishedBy == null || !finishedBy.contains(citizen));
    }

    void join(String citizen) {
        if (status == TaskStatus.OPEN) {
            status = TaskStatus.CLAIMED;
            claimant = citizen;
            return;
        }
        if (crew == null) crew = new ArrayList<>();
        crew.add(citizen);
    }

    /** Removes a holder; returns true when nobody holds the task any more. */
    boolean leave(String citizen) {
        if (citizen.equals(claimant)) claimant = crew == null || crew.isEmpty() ? null : crew.removeFirst();
        else if (crew != null) crew.remove(citizen);
        if (crew != null && crew.isEmpty()) crew = null;
        return claimant == null;
    }

    void reopen() {
        status = TaskStatus.OPEN;
        claimant = null;
        crew = null;
        finishedBy = null;
    }
}
