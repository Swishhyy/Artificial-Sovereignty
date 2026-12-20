package com.swishhyy.artificialsovereignty.world.library;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import java.util.function.BiConsumer;

/**
 * Lets a decision name a starter-library job wherever it names a job (assignments, assign, kingBehavior) without
 * adopting it first: the kingdom gets the library copy with its default values. A job the kingdom already has wins.
 */
public final class LibraryJobs {
    private LibraryJobs() {}

    /** The kingdom's own job, or the library job of that name, or null; changes nothing. */
    public static BehaviorMachine find(KingdomState kingdom, String template) {
        BehaviorMachine own = kingdom.templates.get(template);
        if (own != null) return own;
        StarterLibrary.Job job = StarterLibrary.active().jobs().get(template);
        if (job == null || (hunts(job.machine()) && !FarmingSettings.active().allowHunting())) return null;
        return job.machine();
    }

    /** True when the kingdom has the job, copying the library job in first if needed. */
    public static boolean ensure(KingdomState kingdom, String template, BiConsumer<String, String> events) {
        if (kingdom.templates.containsKey(template)) return true;
        BehaviorMachine machine = find(kingdom, template);
        if (machine == null) return false;
        TemplateLifecycle.publish(kingdom, machine);
        events.accept("adopted", "Adopted library job " + template + " with its default values "
            + machine.parametersOrEmpty() + " because a decision named it; use adopt to change them.");
        return true;
    }

    private static boolean hunts(BehaviorMachine machine) {
        return machine.states().values().stream().anyMatch(state -> state.action().equals("hunt"));
    }
}
