package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import java.util.Map;

/**
 * One behavior primitive's server-side implementation. Must be bounded and local, use only real
 * inventories and blocks, and throw IllegalArgumentException (treated as FAILURE) for bad arguments.
 */
@FunctionalInterface
public interface WorldAction {
    Outcome perform(ActionContext context, Map<String, String> arguments);
}
