package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.Blackboard;
import java.util.Map;
import com.swishhyy.artificialsovereignty.navigation.Journey;

/** Persistent identity, assignment and housing; transient action execution state. */
public final class CitizenState {
    public String uuid;
    public String template;
    public String title = "Citizen";
    public String bed;
    public String bedDimension;
    /** Set while the citizen is out of range of its claim and King; its own chunks stay loaded there. */
    public com.swishhyy.artificialsovereignty.world.loading.LastSeen straySeen;
    public int hungerDays;
    public long lastUpkeepDay = -1;
    public boolean completed;
    public transient BehaviorInterpreter interpreter;
    public transient int waiting;
    public transient long lastSpoken;
    public Long targetBlock;
    public int blueprintIndex;
    /** The build (arguments and anchor) blueprintIndex counts through; null in older saves and after assign. */
    public String blueprintKey;
    public String savedState;
    public transient int actionTicks;
    public transient String currentAction;
    /** The primitive the citizen is running now, e.g. "fell_tree"; shown to players who talk to it. */
    public transient String currentWork;
    /** Stuck detection: where the body last moved from, since when, and how many recoveries were tried there. */
    public transient double stuckX, stuckY, stuckZ;
    public transient long stuckSince;
    public transient int stuckStrikes;
    /** The last failure written to the journal and when, so the same failure repeating every minute is written once. */
    public transient String journaledFailure;
    public transient long journaledFailureTick;
    /** Set after the last recovery: the current step fails once so the job's failure path takes over. */
    public transient boolean abandonStep;
    /** Failed steps since the last successful one; a long streak hands the body back to the default routine. */
    public transient int failStreak;
    /** Trees (base positions) this citizen found no path to; skipped by fell_tree until the list is cleared. */
    public transient java.util.Set<Long> unreachableTrees;
    /** The walk in progress and the closest it has come (blocks), so a long walk that keeps closing in is not cut off. */
    public transient long walkTarget;
    public transient double walkClosest = Double.MAX_VALUE;
    /** Value of actionTicks when the current step last made progress; the try limit counts from here. */
    public transient int progressTick;
    public transient String lastFailure;
    public transient long lastObservation;
    /** The last observation journaled, so an unchanged one is not written again. */
    public transient String lastObservationText;
    /** What the running action last reported, attached to its failure event as the reason. */
    public transient String lastReport;
    public transient long lastOutcomeTick = -10000;
    /** Per-assignment template parameter values; null when the template defaults apply. */
    public Map<String, String> arguments;
    /** set_var variables; null until first used. */
    public Blackboard variables;
    /** Route progress of the running travel or explore action; rebuilt when the action restarts. */
    public transient Journey journey;
    /** Block currently being broken by a paced primitive and the in-reach attempts spent on it. */
    public transient Long breakingBlock;
    public transient int breakingAttempts;
    public transient com.swishhyy.artificialsovereignty.world.gathering.FellingPlan felling;
    public transient com.swishhyy.artificialsovereignty.world.mining.MiningPlan mining;
    public transient com.swishhyy.artificialsovereignty.world.mining.CaveTrip caveTrip;
    /** Mirror of the last task this citizen claimed; the task board's claimant is authoritative and a release can leave this stale. */
    public String taskId;
    /** Melee cooldown, aiming and guard/patrol progress of military primitives. */
    public transient com.swishhyy.artificialsovereignty.world.military.CombatState combat;
    /** Game day of the last completed sleep primitive; -1 until the housing check first sees the citizen. */
    public long lastSleptDay = -1;
    /** Successful actions per template, when housing.json enables characteristics; null otherwise. */
    public Map<String, Integer> experience;
    /** UUID of the enemy citizen holding this citizen prisoner; null when free (and in older saves). */
    public String captor;
    /** Dimension and portal block of a running use_portal; the actor entity itself is replaced when it changes dimension. */
    public transient String portalDeparture;
    public transient Long portalBlock;
    /** Experience points absorbed from real orbs (bounded by ExperienceLevels.MAX_LEVEL); spent by enchant and anvil. */
    public int experiencePoints;

    /** Game time a running fish primitive's bite arrives; rerolled when the action restarts. */
    public transient Long fishingUntil;
    /** Optional characteristics (housing.json); null or -1 while disabled and in older saves. */
    public long bornDay = -1;
    public Integer loyalty;
    public String favouriteFood;
    public java.util.List<String> history;
    /** Game time up to which this citizen's work is measured or estimated; -1 until first seen. */
    public long lastSimulatedTick = -1;
    /** Game time of the last loaded step in this session; 0 means none yet, so no work time is measured. */
    public transient long lastLoadedStepTick;
    /** Assignment a department emergency preempted, restored when the emergency ends; null otherwise. */
    public String preemptedTemplate;
    public Map<String, String> preemptedArguments;
    /** Callers suspended by the call primitive, innermost last; null outside subroutines. */
    public java.util.List<com.swishhyy.artificialsovereignty.world.behavior.CallFrame> callStack;
    /** A finished subroutine's result for the caller state waiting on it, as "template#state#true|false". */
    public String callReturn;
    /** Who last delegated work to this citizen, when, and this citizen's own recent delegations (not saved). */
    public transient String delegatedBy;
    public transient long delegatedAt;
    public transient long delegationWindowStart;
    public transient int delegationsInWindow;
    /** Server tick idle time was last counted for the finished template's report. */
    public transient long idleCountedAt = -1;
    /** Server tick a stopped job was first seen stopped, for the default routine's grace period; -1 when running. */
    public transient long stoppedSeenAt = -1;
    /** Temporary blocks, placed vehicle and pursuit of navigation primitives; null until first used. */
    public com.swishhyy.artificialsovereignty.world.navigation.NavigationRecord navigation;
    /** Personal name the King gave this citizen; null when none (and in older saves). */
    public String givenName;

    public void assign(String template) {
        assign(template, null);
    }

    public void assign(String template, Map<String, String> arguments) {
        this.template = template;
        this.arguments = arguments == null || arguments.isEmpty() ? null : new java.util.LinkedHashMap<>(arguments);
        variables = null;
        completed = false;
        interpreter = null;
        waiting = 0;
        actionTicks = 0;
        targetBlock = null;
        blueprintIndex = 0;
        blueprintKey = null;
        savedState = null;
        felling = null;
        callStack = null;
        callReturn = null;
        idleCountedAt = -1;
    }

    /**
     * Starts the build primitive's progress again at the first block when {@code key} names a different build than
     * the one blueprintIndex belongs to; a retry of the same build resumes. Already placed blocks are skipped anyway.
     */
    public void buildTarget(String key) {
        if (key.equals(blueprintKey)) return;
        blueprintKey = key;
        blueprintIndex = 0;
    }

    public Blackboard blackboard() {
        if (variables == null) variables = new Blackboard();
        return variables;
    }
}
