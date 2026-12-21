package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;

/**
 * Keeps idle bodies busy without a model call: a King or citizen with no job (or whose job stopped) runs the library's
 * {@value #JOB} job until the King names another. Administrators change what it does by editing that library file.
 */
public final class StarterRoutine {
    public static final String JOB = "settle_in";
    /** A King with citizens keeps court instead of labouring; only a King alone runs settle_in. */
    public static final String COURT = "hold_court";
    /** Actions a King may take on himself while citizens exist; everything else is labour for citizens. */
    public static final java.util.Set<String> ROYAL_ACTIONS = java.util.Set.of("observe", "move_to", "wait", "check_condition",
        "send_message", "set_var", "sleep", "eat", "drink", "equip", "unequip", "equip_armor", "unequip_armor", "equip_offhand",
        "unequip_offhand", "select_tool", "attack", "shoot", "raise_shield", "guard", "patrol", "rally", "retreat", "follow", "escort",
        "pursue", "travel", "explore", "scout", "survey_site", "explore_cave", "assess_threat", "find_entity", "find_block", "delegate",
        "manage_department", "call", "trade", "interact", "mount", "dismount", "ride", "alarm", "answer_alert", "request_reinforcement",
        "treat", "place_banner", "arrest", "escort_prisoner", "inventory_storage", "transfer_items", "hand_over", "pay_tribute",
        "collect_wages", "use_portal", "follow_route", "hold_formation", "follow_leader", "throw_potion", "climb", "bridge", "scaffold",
        "dismantle", "fetch", "claim_task", "finish_task", "deliver_to_king");
    /** A job that stopped stays stopped this long (one minute) before the routine takes over, so its result can be read. */
    public static final long STOPPED_GRACE_TICKS = 1200;

    /** Failed steps in a row, with no success between, after which a job counts as stalled. */
    public static final int STALLED_FAILURES = 15;
    /** Steps whose success does not count as progress when judging a stalled job. */
    public static final java.util.Set<String> IDLE_ACTIONS = java.util.Set.of("wait", "observe", "check_condition", "send_message");

    private StarterRoutine() {}

    /** Hands a citizen whose job keeps failing to the default routine; returns the stalled job's name, or null. */
    public static String rescueStalled(KingdomState kingdom, CitizenState citizen) {
        String routine = defaultFor(kingdom, citizen);
        if (citizen.failStreak < STALLED_FAILURES || routine.equals(citizen.template) || citizen.template == null) return null;
        StarterLibrary.Job job = StarterLibrary.active().jobs().get(routine);
        if (job == null) return null;
        String stalled = citizen.template;
        if (!kingdom.templates.containsKey(routine)) TemplateLifecycle.publish(kingdom, job.machine());
        citizen.assign(routine);
        citizen.failStreak = 0;
        return stalled;
    }

    static String defaultFor(KingdomState kingdom, CitizenState citizen) {
        return citizen == kingdom.kingBehavior && !kingdom.workers.isEmpty() ? COURT : JOB;
    }

    /** The first labour action in a job, or null when a King may run it himself (shortcut: jobs it calls are not checked). */
    public static String labour(com.swishhyy.artificialsovereignty.behavior.BehaviorMachine machine) {
        return machine.states().values().stream().map(state -> state.action()).filter(action -> !ROYAL_ACTIONS.contains(action))
            .findFirst().orElse(null);
    }

    /** Who does the labour a King named for himself: whoever has that job, else an idle citizen, else the one failing most. */
    public static CitizenState handFor(KingdomState kingdom, String template) {
        return kingdom.workers.stream().max(java.util.Comparator.comparingInt(worker ->
            worker.template == null || worker.completed ? Integer.MAX_VALUE - 1
                : worker.template.equals(template) ? Integer.MAX_VALUE
                : worker.template.equals(JOB) ? Integer.MAX_VALUE - 2 : worker.failStreak)).orElse(null);
    }

    /** Puts an idle citizen on the default routine; true when it changed something. */
    public static boolean engage(KingdomState kingdom, CitizenState citizen, long tick) {
        // A King still on settle_in once citizens arrive hands the labour over and keeps court.
        if (citizen == kingdom.kingBehavior && JOB.equals(citizen.template) && !kingdom.workers.isEmpty()) citizen.completed = true;
        if (citizen.template != null && !citizen.completed) {
            citizen.stoppedSeenAt = -1;
            return false;
        }
        if (citizen.template != null) {
            if (citizen.stoppedSeenAt < 0) citizen.stoppedSeenAt = tick;
            if (tick - citizen.stoppedSeenAt < STOPPED_GRACE_TICKS) return false;
        }
        citizen.stoppedSeenAt = -1;
        String routine = defaultFor(kingdom, citizen);
        StarterLibrary.Job job = StarterLibrary.active().jobs().get(routine);
        if (job == null) return false;
        if (!kingdom.templates.containsKey(routine)) TemplateLifecycle.publish(kingdom, job.machine());
        citizen.assign(routine);
        return true;
    }
}
