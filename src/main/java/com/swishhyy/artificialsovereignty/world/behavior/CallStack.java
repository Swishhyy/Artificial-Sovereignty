package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Subroutine calls on one citizen. Entering pushes the caller and switches the citizen to the callee;
 * when the callee reaches STOP (or is stopped, or disappears) the caller is restored at its call state,
 * which then completes with the callee's success or failure. The stack is saved with the citizen.
 */
public final class CallStack {
    /** Nested calls allowed below the assigned template. */
    public static final int MAX_DEPTH = 4;
    private static final String SEPARATOR = "#";

    private CallStack() {}

    /** Pushes the caller (resuming at {@code callerState}) and switches the citizen to the callee. */
    public static void enter(CitizenState citizen, String callerState, BehaviorMachine callee, Map<String, String> arguments) {
        List<CallFrame> stack = citizen.callStack == null ? new ArrayList<>() : new ArrayList<>(citizen.callStack);
        if (stack.size() >= MAX_DEPTH)
            throw new IllegalArgumentException("call: subroutines nest at most " + MAX_DEPTH + " deep; current chain "
                + chain(citizen) + "; make the innermost template do the work itself");
        if (callee.id().equals(citizen.template) || stack.stream().anyMatch(frame -> frame.template().equals(callee.id())))
            throw new IllegalArgumentException("call: template " + callee.id() + " is already running in this chain "
                + chain(citizen) + "; recursion is not allowed");
        stack.add(new CallFrame(citizen.template, callerState, citizen.arguments, citizen.variables));
        citizen.assign(callee.id(), arguments);
        citizen.callStack = stack;
    }

    /** The result left for this caller state, consumed once; null when there is none (a fresh call). */
    public static Boolean takeResult(CitizenState citizen, String state) {
        String pending = citizen.callReturn;
        citizen.callReturn = null;
        String prefix = citizen.template + SEPARATOR + state + SEPARATOR;
        return pending != null && pending.startsWith(prefix) ? Boolean.valueOf(pending.substring(prefix.length())) : null;
    }

    /**
     * Restores the innermost caller after its callee finished; returns false when the citizen is not in a call.
     * The caller is rebuilt at its call state on its next tick and receives {@code success}.
     */
    public static boolean returnToCaller(CitizenState citizen, boolean success) {
        if (citizen.callStack == null || citizen.callStack.isEmpty()) return false;
        List<CallFrame> stack = new ArrayList<>(citizen.callStack);
        CallFrame caller = stack.removeLast();
        citizen.assign(caller.template(), caller.arguments());
        citizen.variables = caller.variables();
        citizen.savedState = caller.state();
        citizen.callStack = stack.isEmpty() ? null : stack;
        citizen.callReturn = caller.template() + SEPARATOR + caller.state() + SEPARATOR + success;
        return true;
    }

    /** "outer > inner > current" for messages. */
    static String chain(CitizenState citizen) {
        List<String> names = new ArrayList<>();
        if (citizen.callStack != null) citizen.callStack.forEach(frame -> names.add(frame.template()));
        names.add(citizen.template);
        return String.join(" > ", names);
    }
}
