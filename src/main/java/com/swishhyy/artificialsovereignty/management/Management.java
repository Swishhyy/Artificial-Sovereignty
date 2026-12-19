package com.swishhyy.artificialsovereignty.management;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * A kingdom's task board and departments. Optional for the King: nothing here runs unless the King
 * creates tasks or departments and its templates call the management primitives.
 * Minecraft-free; citizens are identified by UUID strings and "activity" maps each living citizen
 * of the kingdom to the template it is actively running (null when idle).
 */
public final class Management {
    public static final int MAX_ACTIVE_TASKS = 128;
    public static final int MAX_CLOSED_TASKS = 64;
    public static final int MAX_RECENT_FAILURES = 8;
    public static final int MAX_NOTE = 120;
    public static final int MAX_REPORT = 300;
    private static final Gson GSON = new Gson();
    private static final Comparator<Task> CLAIM_ORDER = Comparator.<Task>comparingInt(task -> -task.priority)
        .thenComparingLong(task -> task.deadlineDay == null ? Long.MAX_VALUE : task.deadlineDay)
        .thenComparing(task -> task.id);

    public Map<String, Task> tasks = new LinkedHashMap<>();
    public Map<String, Department> departments = new LinkedHashMap<>();
    public List<String> recentFailures = new ArrayList<>();

    /** Round result of manage_department; the caller assigns the template to {@code assign}. */
    public record DepartmentRound(String department, List<String> assign, List<String> released, String report) {}

    public Management copy() {
        return GSON.fromJson(GSON.toJson(this), Management.class);
    }

    /** Applies the King's task orders, then rejects the result if bounds or dependencies are violated. */
    public void applyTaskOrders(List<TaskOrder> orders, long day) {
        for (TaskOrder order : orders) {
            Task existing = tasks.get(order.id());
            switch (order.operation()) {
                case UPSERT -> tasks.put(order.id(), replacement(existing, order.specification()));
                case CANCEL -> {
                    if (existing == null || existing.status.closed()) throw new IllegalArgumentException("task " + order.id() + " is not open or claimed");
                    close(existing, TaskStatus.CANCELLED, null, day);
                }
                case RELEASE -> {
                    if (existing == null || existing.status != TaskStatus.CLAIMED) throw new IllegalArgumentException("task " + order.id() + " is not claimed");
                    reopen(existing);
                }
            }
        }
        long active = tasks.values().stream().filter(task -> !task.status.closed()).count();
        if (active > MAX_ACTIVE_TASKS) throw new IllegalArgumentException("At most " + MAX_ACTIVE_TASKS + " open or claimed tasks");
        validateDependencies();
        pruneClosed();
    }

    /** Replacing a closed task reopens it; a claimed task stays claimed unless reassigned to someone else. */
    private static Task replacement(Task existing, Task specification) {
        boolean keepClaim = existing != null && existing.status == TaskStatus.CLAIMED
            && (specification.assignee == null || specification.assignee.equals(existing.claimant));
        specification.status = keepClaim ? TaskStatus.CLAIMED : TaskStatus.OPEN;
        specification.claimant = keepClaim ? existing.claimant : null;
        specification.note = null;
        specification.closedDay = null;
        return specification;
    }

    private void validateDependencies() {
        for (Task task : tasks.values()) {
            if (task.status.closed()) continue;
            for (String dependency : task.dependsOn)
                if (!tasks.containsKey(dependency)) throw new IllegalArgumentException("task " + task.id + " depends on unknown task " + dependency);
        }
        Set<String> finished = new HashSet<>();
        for (String id : tasks.keySet()) visit(id, new HashSet<>(), finished);
    }

    private void visit(String id, Set<String> path, Set<String> finished) {
        if (finished.contains(id)) return;
        if (!path.add(id)) throw new IllegalArgumentException("Dependency cycle through task " + id);
        Task task = tasks.get(id);
        if (task != null) for (String dependency : task.dependsOn) visit(dependency, path, finished);
        path.remove(id);
        finished.add(id);
    }

    /** Drops the oldest closed tasks beyond the history bound, keeping any an active task still depends on. */
    private void pruneClosed() {
        Set<String> needed = new HashSet<>();
        tasks.values().stream().filter(task -> !task.status.closed()).forEach(task -> needed.addAll(task.dependsOn));
        List<Task> removable = tasks.values().stream().filter(task -> task.status.closed() && !needed.contains(task.id))
            .sorted(Comparator.comparingLong(task -> task.closedDay == null ? 0 : task.closedDay)).toList();
        long closed = tasks.values().stream().filter(task -> task.status.closed()).count();
        for (int i = 0; i < removable.size() && closed > MAX_CLOSED_TASKS; i++, closed--) tasks.remove(removable.get(i).id);
    }

    public Task heldBy(String citizen) {
        return tasks.values().stream().filter(task -> task.status == TaskStatus.CLAIMED && citizen.equals(task.claimant))
            .findFirst().orElse(null);
    }

    public String departmentOf(String citizen) {
        return departments.entrySet().stream().filter(entry -> entry.getValue().members.contains(citizen))
            .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** True when every dependency is done; failed, cancelled or missing dependencies block the task. */
    public boolean ready(Task task) {
        return task.dependsOn.stream().allMatch(id -> tasks.containsKey(id) && tasks.get(id).status == TaskStatus.DONE);
    }

    /**
     * Claims the highest-priority open task this citizen may take, or returns the task it already holds.
     * Returns null when nothing is claimable. Tasks whose template does not exist are skipped.
     */
    public Task claim(String citizen, Predicate<String> templateAvailable) {
        Task held = heldBy(citizen);
        if (held != null) return held;
        String department = departmentOf(citizen);
        Task task = tasks.values().stream()
            .filter(candidate -> candidate.status == TaskStatus.OPEN)
            .filter(candidate -> candidate.department == null || candidate.department.equals(department))
            .filter(candidate -> candidate.assignee == null || candidate.assignee.equals(citizen))
            .filter(candidate -> candidate.template == null || templateAvailable.test(candidate.template))
            .filter(this::ready)
            .min(CLAIM_ORDER).orElse(null);
        if (task != null) {
            task.status = TaskStatus.CLAIMED;
            task.claimant = citizen;
        }
        return task;
    }

    public Task finish(String citizen, boolean done, String note, long day) {
        Task task = heldBy(citizen);
        if (task == null) throw new IllegalArgumentException("Citizen holds no claimed task");
        String trimmed = note == null || note.isBlank() ? null : note.strip().substring(0, Math.min(MAX_NOTE, note.strip().length()));
        close(task, done ? TaskStatus.DONE : TaskStatus.FAILED, trimmed, day);
        if (!done) {
            recentFailures.add("day " + day + " " + task.id + " by " + shortId(citizen) + (trimmed == null ? "" : ": " + trimmed));
            while (recentFailures.size() > MAX_RECENT_FAILURES) recentFailures.removeFirst();
        }
        pruneClosed();
        return task;
    }

    /**
     * One officer round within the officer's own department only. Each part runs only with its permission:
     * assign_idle staffs idle members up to the quota, release_missing reopens tasks held by citizens no
     * longer in the kingdom (dead; unloaded citizens remain in the roster), report records shortages and failures.
     */
    public DepartmentRound manage(String officer, Map<String, String> activity, Map<String, Integer> officerInventory,
                                  Predicate<String> templateAvailable, long day) {
        String name = departmentOf(officer);
        Department department = name == null ? null : departments.get(name);
        if (department == null || !department.officers.contains(officer)) throw new IllegalArgumentException("Citizen is not an officer of a department");
        if (department.permissions.isEmpty()) throw new IllegalArgumentException("Department " + name + " grants its officers no permissions");
        List<String> assign = department.permits("assign_idle") ? idleToStaff(department, officer, activity, templateAvailable) : List.of();
        List<String> released = department.permits("release_missing") ? releaseMissing(name, department, activity.keySet()) : List.of();
        String report = null;
        if (department.permits("report")) {
            report = report(name, department, activity, officerInventory, day);
            department.lastReport = report;
        }
        return new DepartmentRound(name, assign, released, report);
    }

    private static List<String> idleToStaff(Department department, String officer, Map<String, String> activity,
                                            Predicate<String> templateAvailable) {
        String template = department.defaultTemplate;
        if (template == null || !templateAvailable.test(template)) return List.of();
        long working = department.members.stream().filter(member -> template.equals(activity.get(member))).count();
        long slots = department.workerQuota == null ? department.members.size() : department.workerQuota - working;
        return department.members.stream()
            .filter(member -> !member.equals(officer) && activity.containsKey(member) && activity.get(member) == null)
            .limit(Math.max(0, slots)).toList();
    }

    private List<String> releaseMissing(String name, Department department, Set<String> roster) {
        List<String> released = new ArrayList<>();
        for (Task task : tasks.values()) {
            if (task.status != TaskStatus.CLAIMED || roster.contains(task.claimant)) continue;
            if (!name.equals(task.department) && !department.members.contains(task.claimant)) continue;
            reopen(task);
            released.add(task.id);
        }
        return released;
    }

    private String report(String name, Department department, Map<String, String> activity,
                          Map<String, Integer> officerInventory, long day) {
        List<Task> own = tasks.values().stream().filter(task -> name.equals(task.department)).toList();
        Map<String, Integer> shortage = new TreeMap<>();
        own.stream().filter(task -> !task.status.closed()).forEach(task -> task.requires.forEach((item, count) -> shortage.merge(item, count, Integer::sum)));
        shortage.replaceAll((item, needed) -> needed - officerInventory.getOrDefault(item, 0));
        shortage.values().removeIf(missing -> missing <= 0);
        long idle = department.members.stream().filter(member -> activity.containsKey(member) && activity.get(member) == null).count();
        String text = "day " + day + " open=" + count(own, TaskStatus.OPEN) + " claimed=" + count(own, TaskStatus.CLAIMED)
            + " failed=" + count(own, TaskStatus.FAILED) + " overdue=" + own.stream().filter(task -> task.overdue(day)).count()
            + " idle=" + idle + (shortage.isEmpty() ? "" : " officer lacks " + shortage);
        return text.substring(0, Math.min(MAX_REPORT, text.length()));
    }

    /** Compact King-facing summary: counts, overdue and blocked tasks, failures and per-department staffing. */
    public String summary(long day, Map<String, String> activity, Predicate<String> templateAvailable) {
        if (tasks.isEmpty() && departments.isEmpty()) return "";
        StringBuilder text = new StringBuilder("tasks");
        for (TaskStatus status : TaskStatus.values()) text.append(' ').append(status.name().toLowerCase(java.util.Locale.ROOT)).append('=').append(count(tasks.values(), status));
        List<String> overdue = tasks.values().stream().filter(task -> task.overdue(day)).map(task -> task.id + "(day " + task.deadlineDay + ")").toList();
        if (!overdue.isEmpty()) text.append("; overdue ").append(overdue);
        List<String> blocked = tasks.values().stream().filter(task -> task.status == TaskStatus.OPEN && !ready(task)).map(task -> task.id).toList();
        if (!blocked.isEmpty()) text.append("; blocked by unfinished dependencies ").append(blocked);
        List<String> orphaned = tasks.values().stream().filter(task -> task.status == TaskStatus.CLAIMED && !activity.containsKey(task.claimant))
            .map(task -> task.id).toList();
        if (!orphaned.isEmpty()) text.append("; claimed by dead citizens ").append(orphaned);
        List<String> missingTemplates = tasks.values().stream().filter(task -> !task.status.closed() && task.template != null
            && !templateAvailable.test(task.template)).map(task -> task.id + ":" + task.template).toList();
        if (!missingTemplates.isEmpty()) text.append("; unknown templates ").append(missingTemplates);
        if (!recentFailures.isEmpty()) text.append("; recent failures ").append(recentFailures);
        departments.forEach((name, department) -> {
            long present = department.members.stream().filter(activity::containsKey).count();
            long idle = department.members.stream().filter(member -> activity.containsKey(member) && activity.get(member) == null).count();
            text.append("; department ").append(name).append(" members=").append(present).append(" idle=").append(idle);
            if (department.workerQuota != null) text.append(" quota=").append(department.workerQuota);
            if (department.defaultTemplate != null) text.append(" template=").append(department.defaultTemplate)
                .append(templateAvailable.test(department.defaultTemplate) ? "" : "(unknown)");
            if (department.lastReport != null) text.append(" report: ").append(department.lastReport);
        });
        return text.toString();
    }

    /** Replaces or dissolves departments, keeping each department's last report, and enforces single membership. */
    public void applyDepartmentOrders(Map<String, Department> orders) {
        orders.forEach((name, department) -> {
            Department previous = departments.get(name);
            if (department == null) {
                if (previous == null) throw new IllegalArgumentException("department " + name + " does not exist");
                departments.remove(name);
                return;
            }
            if (previous != null) department.lastReport = previous.lastReport;
            departments.put(name, department);
        });
        if (departments.size() > DepartmentOrder.MAX_DEPARTMENTS) throw new IllegalArgumentException("At most " + DepartmentOrder.MAX_DEPARTMENTS + " departments");
        Map<String, String> membership = new LinkedHashMap<>();
        departments.forEach((name, department) -> department.members.forEach(member -> {
            String other = membership.put(member, name);
            if (other != null) throw new IllegalArgumentException("Citizen " + member + " cannot be in both " + other + " and " + name);
        }));
    }

    private static void close(Task task, TaskStatus status, String note, long day) {
        task.status = status;
        task.note = note;
        task.closedDay = day;
    }

    private static void reopen(Task task) {
        task.status = TaskStatus.OPEN;
        task.claimant = null;
    }

    private static long count(java.util.Collection<Task> tasks, TaskStatus status) {
        return tasks.stream().filter(task -> task.status == status).count();
    }

    private static String shortId(String uuid) {
        return uuid.substring(0, Math.min(8, uuid.length()));
    }
}
