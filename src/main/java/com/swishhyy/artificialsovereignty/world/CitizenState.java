package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;

/** Persistent identity, assignment and housing; transient action execution state. */
public final class CitizenState {
    public String uuid;
    public String template;
    public String title = "Citizen";
    public String bed;
    public String bedDimension;
    public int hungerDays;
    public long lastUpkeepDay = -1;
    public boolean completed;
    public transient BehaviorInterpreter interpreter;
    public transient int waiting;
    public transient long lastSpoken;
    public Long targetBlock;
    public int blueprintIndex;
    public String savedState;
    public transient int actionTicks;
    public transient String currentAction;
    public transient long lastObservation;
    public transient long lastOutcomeTick = -10000;
    public transient com.swishhyy.artificialsovereignty.world.gathering.FellingPlan felling;

    public void assign(String template) {
        this.template = template;
        completed = false;
        interpreter = null;
        waiting = 0;
        actionTicks = 0;
        targetBlock = null;
        blueprintIndex = 0;
        savedState = null;
        felling = null;
    }
}
