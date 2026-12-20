package com.swishhyy.artificialsovereignty.management;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blackboard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A kingdom's task board, departments, shared variables and emergency state. Optional for the King:
 * nothing here runs unless the King creates tasks or departments and its templates call the management
 * primitives. Minecraft-free; citizens are identified by UUID strings and "activity" maps each living
 * citizen of the kingdom to the template it is actively running (null when idle).
 */
public final class Management {
    public static final int MAX_ACTIVE_TASKS = 128;
    public static final int MAX_CLOSED_TASKS = 64;
    public static final int MAX_RECENT_FAILURES = 8;
    public static final int MAX_NOTE = 120;
    public static final int MAX_REPORT = 400;
    public static final int MAX_SHARED_TEMPLATES = 8;
    public static final int MAX_KINGDOM_VARIABLES = 32;
    /** Ticks an officer's department must wait between assistance requests. */
    public static final long REQUEST_INTERVAL_TICKS = 1200;
    private static final Gson GSON = new Gson();
    private static final Comparator<Task> CLAIM_ORDER = Comparator.<Task>comparingInt(task -> -task.priority)
        .thenComparingLong(task -> task.deadlineDay == null ? Long.MAX_VALUE : task.deadlineDay)
        .thenComparing(task -> task.id);

    public Map<String, Task> tasks = new LinkedHashMap<>();
    public Map<String, Department> departments = new LinkedHashMap<>();
    public List<String> recentFailures = new ArrayList<>();
    /** Variables shared kingdom-wide through set_var scope=kingdom and ${kingdom.name}; null until used. */
    public Blackboard variables;
    /** Null until the King first uses the emergency field. */
    public Emergency emergency;
    /** Templates other Kings shared, keyed "king_id:template_id", oldest first; null until one arrives. */
    public Map<String, BehaviorMachine> sharedTemplates;
    private transient TargetClaims targets;

    /** What a routine officer round needs to know about members and stock. */
    public record RoundInput(Map<String, String> activity, Map<String, String> problems,
                             Map<String, Integer> officerInventory, Map<String, Integer> stored, long dayTime) {}

    /**
     * Round result of manage_department; the caller assigns each member in {@code assign} to its template.
     * {@code handed} lists tasks given to members as "task->member".
     */
    public record DepartmentRound(String department, Map<String, String> assign, List<String> released,
                                  List<String> handed, String report) {}

    public Management copy() {
        return GSON.fromJson(GSON.toJson(this), Management.class);
    }

    public Blackboard variables() {
        if (variables == null) variables = new Blackboard();
        return variables;
    }

    public Emergency emergency() {
        if (emergency == null) emergency = new Emergency();
        return emergency;
    }

    public TargetClaims targets() {
        if (targets == null) targets = new TargetClaims();
        return targets;
    }

    /** A department runs its emergency template during its own or the kingdom's emergency. */
    public boolean inEmergency(Department department) {
        return department.emergency || emergency != null && emergency.active;
    }

    /** True when the kingdom or the citizen's department is in an emergency. */
    public boolean emergencyFor(String citizen) {
        String name = departmentOf(citizen);
        return emergency != null && emergency.active || name != null && departments.get(name).emergency;
    }

    /** Keeps a template another King shared until this King adopts it; the oldest offer goes first. */
    public void offerTemplate(String key, BehaviorMachine machine) {
        if (sharedTemplates == null) sharedTemplates = new LinkedHashMap<>();
        sharedTemplates.remove(key);
        sharedTemplates.put(key, machine);
        while (sharedTemplates.size() > MAX_SHARED_TEMPLATES) sharedTemplates.remove(sharedTemplates.keySet().iterator().next());
    }

    /** Applies the King's task orders, then rejects the result if bounds or dependencies are violated. */
    public void applyTaskOrders(List<TaskOrder> orders, long day) {
        for (TaskOrder order : orders) {
            Task existing = tasks.get(order.id());
            switch (order.operation()) {
                case UPSERT -> tasks.put(order.id(), replacement(existing, order.specification()));
                case CANCEL -> {
                    if (existing == null || existing.status.closed())
                        throw new IllegalArgumentException("tasks: cannot cancel " + order.id() + ", it is not open or claimed; open tasks: " + activeIds());
                    close(existing, TaskStatus.CANCELLED, null, day);
                }
                case RELEASE -> {
                    if (existing == null || existing.status != TaskStatus.CLAIMED)
                        throw new IllegalArgumentException("tasks: cannot release " + order.id() + ", it is not claimed; claimed tasks: "
                            + tasks.values().stream().filter(task -> task.status == TaskStatus.CLAIMED).map(task -> task.id).toList());
                    existing.reopen();
                }
            }
        }
        long active = tasks.values().stream().filter(task -> !task.status.closed()).count();
        if (active > MAX_ACTIVE_TASKS)
            throw new IllegalArgumentException("tasks: at most " + MAX_ACTIVE_TASKS + " open or claimed tasks, this would leave " + active
                + "; cancel some first, e.g. {\"op\":\"cancel\",\"id\":\"old_task\"}");
        validateDependencies();
        pruneClosed();
    }

    private List<String> activeIds() {
        return tasks.values().stream().filter(task -> !task.status.closed()).map(task -> task.id).toList();
    }

    /** Replacing a closed task reopens it; a claimed task stays claimed unless reassigned to someone else. */
    private static Task replacement(Task existing, Task specification) {
        boolean keepClaim = existing != null && existing.status == TaskStatus.CLAIMED
            && (specification.assignee == null || specification.assignee.equals(existing.claimant));
        specification.status = keepClaim ? TaskStatus.CLAIMED : TaskStatus.OPEN;
        specification.claimant = keepClaim ? existing.claimant : null;
        specification.crew = keepClaim ? existing.crew : null;
        specification.finishedBy = keepClaim ? existing.finishedBy : null;
        specification.note = null;
        specification.closedDay = null;
        return specification;
    }

    private void validateDependencies() {
        for (Task task : tasks.values()) {
            if (task.status.closed()) continue;
            for (String dependency : task.dependsOn)
                if (!tasks.containsKey(dependency))
                    throw new IllegalArgumentException("tasks: task " + task.id + " depends on unknown task '" + dependency
                        + "'; known tasks: " + tasks.keySet() + ". Create it in the same list or drop it from dependsOn");
        }
        Set<String> finished = new HashSet<>();
        for (String id : tasks.keySet()) visit(id, new HashSet<>(), finished);
    }

    private void visit(String id, Set<String> path, Set<String> finished) {
        if (finished.contains(id)) return;
        if (!path.add(id))
            throw new IllegalArgumentException("tasks: dependency cycle through task " + id + " (" + path
                + "); dependsOn must point only to earlier steps");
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
        return tasks.values().stream().filter(task -> task.heldBy(citizen)).findFirst().orElse(null);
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
     * Claims the highest-priority task this citizen may take (an open task, or a free slot of a claimed group
     * task), or returns the task it already holds. Returns null when nothing is claimable. Tasks whose template
     * does not exist are skipped.
     */
    public Task claim(String citizen, Predicate<String> templateAvailable) {
        Task held = heldBy(citizen);
        if (held != null) return held;
        String department = departmentOf(citizen);
        Task task = tasks.values().stream()
            .filter(candidate -> candidate.admits(citizen))
            .filter(candidate -> candidate.department == null || candidate.department.equals(department))
            .filter(candidate -> candidate.assignee == null || candidate.assignee.equals(citizen))
            .filter(candidate -> candidate.template == null || templateAvailable.test(candidate.template))
            .filter(this::ready)
            .min(CLAIM_ORDER).orElse(null);
        if (task != null) task.join(citizen);
        return task;
    }

    /**
     * Closes this citizen's part of its task. A failure fails the whole task. In a group task, "done" leaves the
     * crew and the task is done when its last holder finishes; finished members cannot claim it again.
     */
    public Task finish(String citizen, boolean done, String note, long day) {
        Task task = heldBy(citizen);
        if (task == null) throw new IllegalArgumentException("finish_task: you hold no claimed task; run claim_task first, then finish_task outcome=done");
        String trimmed = note == null || note.isBlank() ? null : note.strip().substring(0, Math.min(MAX_NOTE, note.strip().length()));
        if (!done) {
            close(task, TaskStatus.FAILED, trimmed, day);
            recentFailures.add("day " + day + " " + task.id + " by " + shortId(citizen) + (trimmed == null ? "" : ": " + trimmed));
            while (recentFailures.size() > MAX_RECENT_FAILURES) recentFailures.removeFirst();
        } else if (task.slots() > 1) {
            if (task.finishedBy == null) task.finishedBy = new ArrayList<>();
            task.finishedBy.add(citizen);
            if (task.leave(citizen)) close(task, TaskStatus.DONE, trimmed, day);
        } else {
            close(task, TaskStatus.DONE, trimmed, day);
        }
        pruneClosed();
        return task;
    }

    /** The officer's department, after checking that the officer holds the permission. */
    private String officerDepartment(String officer, String permission) {
        String name = departmentOf(officer);
        Department department = name == null ? null : departments.get(name);
        if (department == null)
            throw new IllegalArgumentException("manage_department: you are in no department; the King lists members and officers in the departments field");
        Set<String> powers = department.powers(officer);
        if (powers.isEmpty())
            throw new IllegalArgumentException("manage_department: department " + name + " grants you no permissions; the King sets them, e.g. \"permissions\":[\"assign_idle\",\"report\"] for officers or a role's permissions");
        if (permission != null && !powers.contains(permission))
            throw new IllegalArgumentException("manage_department: " + permission + " is not among your permissions " + powers + " in department " + name);
        return name;
    }

    /**
     * One routine officer round within the officer's own department only. Each part runs only with its permission:
     * assign_tasks hands open department tasks to idle members, assign_idle staffs idle members with the active
     * shift's (else the default) template up to the quota and moves members to the current shift, release_missing
     * frees tasks held by citizens no longer in the kingdom, report records shortages, problems and failures.
     */
    public DepartmentRound manage(String officer, RoundInput input, Predicate<String> templateAvailable, long day) {
        String name = officerDepartment(officer, null);
        Department department = departments.get(name);
        Set<String> powers = department.powers(officer);
        Map<String, String> activity = new LinkedHashMap<>(input.activity());
        Map<String, String> assign = new LinkedHashMap<>();
        List<String> handed = powers.contains("assign_tasks") ? handOutTasks(name, department, officer, activity, assign, templateAvailable) : List.of();
        if (powers.contains("assign_idle") && !inEmergency(department)) staff(department, officer, activity, assign, templateAvailable, input.dayTime());
        List<String> released = powers.contains("release_missing") ? releaseMissing(name, department, input.activity().keySet()) : List.of();
        String report = null;
        if (powers.contains("report")) {
            report = report(name, department, input, day);
            department.lastReport = report;
        }
        return new DepartmentRound(name, assign, released, handed, report);
    }

    private List<String> handOutTasks(String name, Department department, String officer, Map<String, String> activity,
                                      Map<String, String> assign, Predicate<String> templateAvailable) {
        Set<String> busy = new HashSet<>();
        tasks.values().forEach(task -> {
            busy.addAll(task.holders());
            if (task.status == TaskStatus.OPEN && task.assignee != null) busy.add(task.assignee);
        });
        List<String> handed = new ArrayList<>();
        List<Task> open = tasks.values().stream().filter(task -> task.status == TaskStatus.OPEN && name.equals(task.department)
            && task.assignee == null && task.slots() == 1 && ready(task)
            && (task.template == null || templateAvailable.test(task.template))).sorted(CLAIM_ORDER).toList();
        for (Task task : open) {
            String member = department.members.stream().filter(candidate -> !candidate.equals(officer) && !busy.contains(candidate)
                && activity.containsKey(candidate) && activity.get(candidate) == null).findFirst().orElse(null);
            if (member == null) break;
            task.assignee = member;
            busy.add(member);
            handed.add(task.id + "->" + shortId(member));
            if (task.template != null) {
                assign.put(member, task.template);
                activity.put(member, task.template);
            }
        }
        return handed;
    }

    private static void staff(Department department, String officer, Map<String, String> activity, Map<String, String> assign,
                              Predicate<String> templateAvailable, long dayTime) {
        String template = department.staffingTemplate(dayTime);
        if (template == null || !templateAvailable.test(template)) return;
        Set<String> shiftTemplates = department.shifts == null ? Set.of()
            : department.shifts.stream().map(Department.Shift::template).collect(Collectors.toSet());
        for (String member : department.members) {
            String running = activity.get(member);
            if (!member.equals(officer) && running != null && shiftTemplates.contains(running) && !running.equals(template)) {
                assign.put(member, template);
                activity.put(member, template);
            }
        }
        long working = department.members.stream().filter(member -> template.equals(activity.get(member))).count();
        long slots = department.workerQuota == null ? department.members.size() : department.workerQuota - working;
        department.members.stream()
            .filter(member -> !member.equals(officer) && activity.containsKey(member) && activity.get(member) == null)
            .limit(Math.max(0, slots)).forEach(member -> assign.put(member, template));
    }

    /** Frees the slots of holders no longer in the roster; a task nobody holds any more reopens. */
    private List<String> releaseMissing(String name, Department department, Set<String> roster) {
        List<String> released = new ArrayList<>();
        for (Task task : tasks.values()) {
            if (task.status != TaskStatus.CLAIMED) continue;
            List<String> missing = task.holders().stream().filter(holder -> !roster.contains(holder)).toList();
            if (missing.isEmpty()) continue;
            if (!name.equals(task.department) && missing.stream().noneMatch(department.members::contains)) continue;
            boolean empty = false;
            for (String holder : missing) empty = task.leave(holder);
            if (empty) task.reopen();
            released.add(task.id);
        }
        return released;
    }

    /** distribute: gives each member whose role names a template that template, unless it holds a task or is the officer. */
    public Map<String, String> distribute(String officer, Map<String, String> activity, Predicate<String> templateAvailable) {
        String name = officerDepartment(officer, "distribute");
        Department department = departments.get(name);
        if (department.roleOf == null || department.roleOf.isEmpty())
            throw new IllegalArgumentException("manage_department distribute: department " + name
                + " has no roleOf; the King maps members to roles, e.g. \"roles\":{\"miner\":{\"template\":\"miner_v1\"}},\"roleOf\":{\"<uuid>\":\"miner\"}");
        Map<String, String> assign = new LinkedHashMap<>();
        if (inEmergency(department)) return assign;
        department.roleOf.forEach((member, role) -> {
            String template = department.roles.get(role).template();
            if (template == null || member.equals(officer) || !activity.containsKey(member) || heldBy(member) != null
                || template.equals(activity.get(member)) || !templateAvailable.test(template)) return;
            assign.put(member, template);
        });
        return assign;
    }

    /**
     * request_assistance: records a request in another department (when named) and returns the department name
     * for the King's inbox. Limited to one request per department every {@link #REQUEST_INTERVAL_TICKS}.
     */
    public String requestAssistance(String officer, String target, String note, long tick, long day) {
        String name = officerDepartment(officer, "request_assistance");
        Department department = departments.get(name);
        if (department.lastRequestTick != Department.NEVER && tick - department.lastRequestTick < REQUEST_INTERVAL_TICKS)
            throw new IllegalArgumentException("manage_department request_assistance: department " + name + " asked "
                + (tick - department.lastRequestTick) + " ticks ago; wait " + REQUEST_INTERVAL_TICKS + " ticks between requests");
        if (target != null && (!departments.containsKey(target) || target.equals(name)))
            throw new IllegalArgumentException("manage_department request_assistance: department '" + target
                + "' must be another existing department; known: " + departments.keySet());
        department.lastRequestTick = tick;
        if (target != null) departments.get(target).addRequest("day " + day + " from " + name + ": " + note);
        return name;
    }

    /** respond_emergency / stand_down: sets the officer's department emergency flag and returns its name. */
    public String declareEmergency(String officer, boolean on) {
        String name = officerDepartment(officer, "respond_emergency");
        Department department = departments.get(name);
        if (on && department.emergencyTemplate == null)
            throw new IllegalArgumentException("manage_department respond_emergency: department " + name
                + " has no emergencyTemplate; the King sets one, e.g. \"emergencyTemplate\":\"defend_gate\"");
        department.emergency = on;
        return name;
    }

    private String report(String name, Department department, RoundInput input, long day) {
        Map<String, String> activity = input.activity();
        List<Task> own = tasks.values().stream().filter(task -> name.equals(task.department)).toList();
        Map<String, Integer> shortage = new TreeMap<>();
        own.stream().filter(task -> !task.status.closed()).forEach(task -> task.requires.forEach((item, count) -> shortage.merge(item, count, Integer::sum)));
        shortage.replaceAll((item, needed) -> needed - input.officerInventory().getOrDefault(item, 0) - input.stored().getOrDefault(item, 0));
        shortage.values().removeIf(missing -> missing <= 0);
        long idle = department.members.stream().filter(member -> activity.containsKey(member) && activity.get(member) == null).count();
        Map<String, List<String>> problems = new TreeMap<>();
        department.members.forEach(member -> {
            String problem = input.problems().get(member);
            if (problem != null) problems.computeIfAbsent(problem, ignored -> new ArrayList<>()).add(shortId(member));
        });
        String budget = department.budgetUse(day);
        String text = "day " + day + " open=" + count(own, TaskStatus.OPEN) + " claimed=" + count(own, TaskStatus.CLAIMED)
            + " failed=" + count(own, TaskStatus.FAILED) + " overdue=" + own.stream().filter(task -> task.overdue(day)).count()
            + " idle=" + idle + (problems.isEmpty() ? "" : " " + problems)
            + (shortage.isEmpty() ? "" : " officer and storage lack " + shortage)
            + (budget.isEmpty() ? "" : " budget " + budget)
            + (department.requests == null ? "" : " requests " + department.requests);
        return text.substring(0, Math.min(MAX_REPORT, text.length()));
    }

    /** Compact King-facing summary: counts, overdue and blocked tasks, failures, staffing and shared state. */
    public String summary(long day, Map<String, String> activity, Predicate<String> templateAvailable) {
        boolean shared = variables != null && !variables.isEmpty() || sharedTemplates != null && !sharedTemplates.isEmpty()
            || emergency != null && !emergency.summary().isEmpty();
        if (tasks.isEmpty() && departments.isEmpty() && !shared) return "";
        StringBuilder text = new StringBuilder("tasks");
        for (TaskStatus status : TaskStatus.values()) text.append(' ').append(status.name().toLowerCase(java.util.Locale.ROOT)).append('=').append(count(tasks.values(), status));
        if (emergency != null && !emergency.summary().isEmpty()) text.append("; emergency ").append(emergency.summary());
        List<String> overdue = tasks.values().stream().filter(task -> task.overdue(day)).map(task -> task.id + "(day " + task.deadlineDay + ")").toList();
        if (!overdue.isEmpty()) text.append("; overdue ").append(overdue);
        List<String> blocked = tasks.values().stream().filter(task -> task.status == TaskStatus.OPEN && !ready(task)).map(task -> task.id).toList();
        if (!blocked.isEmpty()) text.append("; blocked by unfinished dependencies ").append(blocked);
        List<String> groups = tasks.values().stream().filter(task -> !task.status.closed() && task.slots() > 1)
            .map(task -> task.id + " crew " + task.holders().size() + "/" + task.slots()).toList();
        if (!groups.isEmpty()) text.append("; group tasks ").append(groups);
        List<String> unmet = tasks.values().stream().filter(task -> !task.status.closed() && task.unmet != null && !task.unmet.isEmpty())
            .map(task -> task.id + " " + task.reserve + " short " + task.unmet).toList();
        if (!unmet.isEmpty()) text.append("; unmet reservations ").append(unmet);
        List<String> orphaned = tasks.values().stream().filter(task -> task.status == TaskStatus.CLAIMED
            && task.holders().stream().anyMatch(holder -> !activity.containsKey(holder))).map(task -> task.id).toList();
        if (!orphaned.isEmpty()) text.append("; claimed by dead citizens ").append(orphaned);
        List<String> missingTemplates = tasks.values().stream().filter(task -> !task.status.closed() && task.template != null
            && !templateAvailable.test(task.template)).map(task -> task.id + ":" + task.template).toList();
        if (!missingTemplates.isEmpty()) text.append("; unknown templates ").append(missingTemplates);
        if (!recentFailures.isEmpty()) text.append("; recent failures ").append(recentFailures);
        if (variables != null && !variables.isEmpty()) text.append("; kingdom variables ").append(variables);
        if (sharedTemplates != null && !sharedTemplates.isEmpty())
            text.append("; templates offered by other Kings (adopt with templates.adopt) ").append(sharedTemplates.keySet());
        departments.forEach((name, department) -> describe(text, name, department, day, activity, templateAvailable));
        return text.toString();
    }

    private void describe(StringBuilder text, String name, Department department, long day, Map<String, String> activity,
                          Predicate<String> templateAvailable) {
        long present = department.members.stream().filter(activity::containsKey).count();
        long idle = department.members.stream().filter(member -> activity.containsKey(member) && activity.get(member) == null).count();
        text.append("; department ").append(name).append(" members=").append(present).append(" idle=").append(idle);
        if (department.workerQuota != null) text.append(" quota=").append(department.workerQuota);
        if (department.defaultTemplate != null) text.append(" template=").append(department.defaultTemplate)
            .append(templateAvailable.test(department.defaultTemplate) ? "" : "(unknown)");
        if (department.roles != null) text.append(" roles=").append(department.roles.keySet());
        if (department.shifts != null) text.append(" shifts=").append(department.shifts.size());
        if (inEmergency(department)) text.append(" EMERGENCY template=").append(department.emergencyTemplate);
        String budget = department.budgetUse(day);
        if (!budget.isEmpty()) text.append(" budget ").append(budget);
        if (department.variables != null && !department.variables.isEmpty()) text.append(" variables ").append(department.variables);
        if (department.lastReport != null) text.append(" report: ").append(department.lastReport);
    }

    /** Replaces or dissolves departments, keeping each department's runtime state, and enforces single membership. */
    public void applyDepartmentOrders(Map<String, Department> orders) {
        orders.forEach((name, department) -> {
            Department previous = departments.get(name);
            if (department == null) {
                if (previous == null)
                    throw new IllegalArgumentException("departments: cannot dissolve " + name + ", no such department; known: " + departments.keySet());
                departments.remove(name);
                return;
            }
            if (previous != null) {
                department.lastReport = previous.lastReport;
                department.variables = previous.variables;
                department.withdrawn = previous.withdrawn;
                department.withdrawnDay = previous.withdrawnDay;
                department.emergency = previous.emergency && department.emergencyTemplate != null;
                department.requests = previous.requests;
            }
            departments.put(name, department);
        });
        if (departments.size() > DepartmentOrder.MAX_DEPARTMENTS)
            throw new IllegalArgumentException("departments: at most " + DepartmentOrder.MAX_DEPARTMENTS + " departments; dissolve one with \"name\":null");
        Map<String, String> membership = new LinkedHashMap<>();
        departments.forEach((name, department) -> department.members.forEach(member -> {
            String other = membership.put(member, name);
            if (other != null)
                throw new IllegalArgumentException("departments: citizen " + member + " cannot be in both " + other + " and " + name
                    + "; a citizen belongs to at most one department, so remove it from one members list");
        }));
    }

    private static void close(Task task, TaskStatus status, String note, long day) {
        task.status = status;
        task.note = note;
        task.closedDay = day;
    }

    private static long count(java.util.Collection<Task> tasks, TaskStatus status) {
        return tasks.stream().filter(task -> task.status == status).count();
    }

    private static String shortId(String uuid) {
        return uuid.substring(0, Math.min(8, uuid.length()));
    }
}
