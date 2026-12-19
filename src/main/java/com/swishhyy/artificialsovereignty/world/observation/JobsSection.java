package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The "jobs" observation section: each King-authored behavior template as a job, with how many
 * citizens hold it and which state they are in, plus citizens without a job. Building blueprints
 * are reported separately. Minecraft-free.
 */
public final class JobsSection {
    public static final int MAX_CHARACTERS = 1500;
    static final String STOPPED = "stopped";
    static final String NOT_RUNNING = "not started";

    private JobsSection() {}

    public static String render(Map<String, BehaviorMachine> templates, List<CitizenState> workers) {
        StringBuilder text = new StringBuilder();
        for (var job : new TreeMap<>(templates).entrySet()) {
            Map<String, Integer> states = new TreeMap<>();
            for (CitizenState worker : workers)
                if (job.getKey().equals(worker.template)) states.merge(state(worker), 1, Integer::sum);
            if (!text.isEmpty()) text.append("; ");
            text.append(job.getKey()).append(" (").append(job.getValue().states().size()).append(" states): ");
            int holders = states.values().stream().mapToInt(Integer::intValue).sum();
            text.append(holders == 0 ? "nobody assigned" : holders + " citizens " + states);
        }
        long jobless = workers.stream().filter(worker -> worker.template == null || !templates.containsKey(worker.template)).count();
        if (jobless > 0) text.append(text.isEmpty() ? "" : "; ").append("without a job: ").append(jobless);
        return text.toString();
    }

    private static String state(CitizenState worker) {
        if (worker.completed) return STOPPED;
        return worker.interpreter == null ? NOT_RUNNING : worker.interpreter.currentState();
    }
}
