package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/**
 * delegate: the King, or an officer of the target's department, assigns a template to another citizen.
 * Refuses delegating straight back to whoever just delegated to the actor, and limits each actor's rate.
 */
public final class DelegateAction implements WorldAction {
    /** A citizen may not delegate back to its delegator for this long, which breaks A-B-A ping-pong. */
    static final long LOOP_WINDOW_TICKS = 1200;
    static final long RATE_WINDOW_TICKS = 1200;
    static final int MAX_DELEGATIONS_PER_WINDOW = 4;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        KingdomState kingdom = context.kingdom();
        String template = arguments.get("template");
        if (template == null || !kingdom.templates.containsKey(template))
            throw new IllegalArgumentException("delegate rejected: template '" + template + "' does not exist; known: " + kingdom.templates.keySet());
        String actor = context.actor().getStringUUID();
        String target = arguments.get("citizen");
        CitizenState subordinate = kingdom.workers.stream().filter(worker -> worker.uuid.equals(target) && !worker.uuid.equals(actor))
            .findFirst().orElse(null);
        if (subordinate == null)
            throw new IllegalArgumentException("delegate rejected: '" + target + "' is not another living citizen of this kingdom");
        authorize(kingdom, actor, target);
        CitizenState self = context.citizen();
        long tick = context.server().getTickCount();
        if (target.equals(self.delegatedBy) && tick - self.delegatedAt < LOOP_WINDOW_TICKS)
            throw new IllegalArgumentException("delegate rejected: " + shortId(target) + " delegated to you " + (tick - self.delegatedAt)
                + " ticks ago; delegating straight back would loop. Wait " + LOOP_WINDOW_TICKS + " ticks or ask the King");
        if (tick - self.delegationWindowStart >= RATE_WINDOW_TICKS) {
            self.delegationWindowStart = tick;
            self.delegationsInWindow = 0;
        }
        if (self.delegationsInWindow >= MAX_DELEGATIONS_PER_WINDOW)
            throw new IllegalArgumentException("delegate rejected: at most " + MAX_DELEGATIONS_PER_WINDOW + " delegations per "
                + RATE_WINDOW_TICKS + " ticks; add a wait state");
        self.delegationsInWindow++;
        subordinate.assign(template);
        subordinate.delegatedBy = actor;
        subordinate.delegatedAt = tick;
        return Outcome.SUCCESS;
    }

    /** Only the King, or an officer of the target's own department, may reassign a citizen. */
    private static void authorize(KingdomState kingdom, String actor, String target) {
        if (actor.equals(kingdom.kingUuid)) return;
        Management board = kingdom.management;
        String name = board == null ? null : board.departmentOf(target);
        Department department = name == null ? null : board.departments.get(name);
        if (department == null || !department.officers.contains(actor))
            throw new IllegalArgumentException("delegate rejected: only the King or an officer of " + shortId(target)
                + "'s department (" + (name == null ? "none" : name) + ") may reassign it");
    }

    private static String shortId(String uuid) {
        return uuid.substring(0, Math.min(8, uuid.length()));
    }
}
