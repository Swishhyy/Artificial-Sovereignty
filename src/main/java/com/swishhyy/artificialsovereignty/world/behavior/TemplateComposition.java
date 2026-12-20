package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.ArgumentRule;
import com.swishhyy.artificialsovereignty.behavior.ArgumentRule.IdKind;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveArguments;
import com.swishhyy.artificialsovereignty.behavior.TemplateReferences;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Map;

/**
 * Turns a parsed template into the graph that will be published in this kingdom: merges it with the template it
 * extends, then checks what needs the live world: referenced templates and call cycles, and literal item, block
 * and entity IDs against the game's registries. Read-only; publishing stays with {@link com.swishhyy.artificialsovereignty.world.TemplateLifecycle}.
 */
public final class TemplateComposition {
    public static final int MAX_TEMPLATES = 128;

    private TemplateComposition() {}

    /** Merges a freshly parsed design with the template it extends, if any, then {@link #verify verifies} it. */
    public static BehaviorMachine prepare(KingdomState kingdom, BehaviorMachine parsed) {
        BehaviorMachine machine = parsed;
        if (parsed.parent() != null) {
            BehaviorMachine parent = kingdom.templates.get(parsed.parent());
            if (parent == null)
                throw new IllegalArgumentException("Behavior field 'extends': template '" + parsed.parent() + "' does not exist; known: "
                    + kingdom.templates.keySet());
            machine = BehaviorMachine.extend(parent, parsed);
        }
        return verify(kingdom, machine);
    }

    /** World checks for a complete graph about to be published (a new design, copy or adopted offer). */
    public static BehaviorMachine verify(KingdomState kingdom, BehaviorMachine machine) {
        if (!kingdom.templates.containsKey(machine.id()) && kingdom.templates.size() >= MAX_TEMPLATES)
            throw new IllegalArgumentException("Behavior '" + machine.id() + "': the kingdom already has " + MAX_TEMPLATES
                + " templates; retire one first, e.g. \"templates\":{\"retire\":[\"old_id\"]}");
        TemplateReferences.check(machine, kingdom.templates);
        checkRegistryIds(machine);
        return machine;
    }

    private static void checkRegistryIds(BehaviorMachine machine) {
        for (var entry : machine.states().entrySet()) {
            String where = "State '" + entry.getKey() + "'";
            var state = entry.getValue();
            Map<String, IdKind> ids = "check_condition".equals(state.action()) && state.arguments() != null
                ? conditionIds(state.arguments()) : PrimitiveArguments.ids(state.action());
            check(where + " field 'arguments'", ids, state.arguments());
            if (state.transitions() != null)
                for (var transition : state.transitions()) check(where + " transition 'when'", conditionIds(transition.when()), transition.when());
        }
        for (var interrupt : machine.interruptsOrEmpty()) check("interrupt 'when'", conditionIds(interrupt.when()), interrupt.when());
    }

    private static Map<String, IdKind> conditionIds(Map<String, String> condition) {
        ArgumentRule rule = ConditionCatalog.rule(condition);
        return rule == null ? Map.of() : rule.ids();
    }

    private static void check(String where, Map<String, IdKind> ids, Map<String, String> arguments) {
        if (arguments == null) return;
        ids.forEach((key, kind) -> {
            String value = arguments.get(key);
            if (value == null || !ArgumentRule.literal(value)) return;
            if (kind == IdKind.BLOCK && value.startsWith("#")) return; // a block tag; an unknown tag finds nothing and says so
            var id = GatheringSupport.id(value);
            boolean known = switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.getOptional(id).isPresent();
                case BLOCK -> BuiltInRegistries.BLOCK.getOptional(id).isPresent();
                case ENTITY -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent();
            };
            if (!known)
                throw new IllegalArgumentException(where + " '" + key + "': no " + kind.name().toLowerCase(java.util.Locale.ROOT) + " '" + value
                    + "' exists in this game; check the spelling, e.g. \"" + key + "\":\"oak_log\", or ask {\"knowledge\":[\"" + value + "\"]}");
        });
    }
}
