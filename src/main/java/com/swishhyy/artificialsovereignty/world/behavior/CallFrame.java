package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.Blackboard;
import java.util.Map;

/** A caller suspended by the call primitive: its template, the call state to resume, its args and variables. */
public record CallFrame(String template, String state, Map<String, String> arguments, Blackboard variables) {}
