package com.swishhyy.artificialsovereignty.knowledge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Expands an item into an ordered multi-stage production plan over a recipe book, consuming any
 * available stock first. Unknown, cyclic or too-deep items become raw requirements (gather, mine,
 * trade). Recipes that merely pack or unpack another form of the wanted item (ingot from block or
 * nugget) are used only when nothing else makes it. With stock, the first few recipes and slot
 * alternatives are tried against a copy of the stock and one that needs nothing raw is preferred
 * (birch planks when only birch logs are held); otherwise the plan shows one path, which does not
 * prove the item cannot be made another way. Minecraft-free; the live book is supplied.
 */
public final class RecipePlanner {
    public static final int MAX_DEPTH = 6;
    public static final int MAX_QUANTITY = 4096;
    /** Recipes and slot alternatives tried against stock per decision. */
    public static final int MAX_TRIALS = 4;
    /** Trials may nest this deep (a recipe trial still picks the right variant); deeper ones take the first. */
    private static final int TRIAL_NESTING = 2;

    /** One way to make an item: each slot lists interchangeable item IDs, one unit of one is consumed per craft. */
    public record Option(String station, int count, List<List<String>> slots) {}

    @FunctionalInterface
    public interface Book {
        List<Option> recipesFor(String item);
    }

    /** Steps in dependency order, raw items still to obtain, and stock the plan consumes. */
    public record Plan(List<String> steps, Map<String, Integer> raw, Map<String, Integer> used) {
        public boolean readyNow() {
            return raw.isEmpty();
        }
    }

    private final Book book;
    private final Map<String, Integer> stock;
    private final List<String> steps = new ArrayList<>();
    private final Map<String, Integer> raw = new TreeMap<>();
    private final Map<String, Integer> used = new TreeMap<>();
    /** Remaining trial nesting; 0 plans without looking ahead. */
    private final int trialLevels;
    private final boolean trials;

    private RecipePlanner(Book book, Map<String, Integer> available, int trialLevels) {
        this.book = book;
        this.stock = new LinkedHashMap<>(available);
        this.trialLevels = trialLevels;
        this.trials = trialLevels > 0 && !available.isEmpty();
    }

    public static Plan plan(String item, int quantity, Book book, Map<String, Integer> available) {
        if (quantity < 1 || quantity > MAX_QUANTITY) throw new IllegalArgumentException("quantity must be 1-" + MAX_QUANTITY);
        RecipePlanner planner = new RecipePlanner(book, available, TRIAL_NESTING);
        planner.expand(item, quantity, new HashSet<>());
        return new Plan(List.copyOf(planner.steps), planner.raw, planner.used);
    }

    private void expand(String item, int need, Set<String> path) {
        int fromStock = Math.min(need, stock.getOrDefault(item, 0));
        if (fromStock > 0) {
            stock.merge(item, -fromStock, Integer::sum);
            used.merge(item, fromStock, Integer::sum);
            need -= fromStock;
        }
        if (need == 0) return;
        Option option = path.size() >= MAX_DEPTH || path.contains(item) ? null : choose(item, need, path);
        if (option == null) {
            raw.merge(item, need, Integer::sum);
            return;
        }
        craft(item, need, option, path);
    }

    private void craft(String item, int need, Option option, Set<String> path) {
        int crafts = (need + option.count() - 1) / option.count();
        Map<String, Integer> inputs = new TreeMap<>();
        for (List<String> slot : option.slots()) inputs.merge(pick(slot, crafts, path), crafts, Integer::sum);
        path.add(item);
        inputs.forEach((input, amount) -> expand(input, amount, path));
        path.remove(item);
        steps.add(option.station() + ": " + crafts + "x -> " + crafts * option.count() + " " + KnowledgeQuery.shortId(item)
            + " from " + describe(inputs));
        int surplus = crafts * option.count() - need;
        if (surplus > 0) stock.merge(item, surplus, Integer::sum);
    }

    /**
     * First option without a cycle, preferring ones that are not a packed or unpacked form of the item;
     * with stock, the first candidates that stock alone can satisfy win.
     */
    private Option choose(String item, int need, Set<String> path) {
        List<Option> candidates = new ArrayList<>();
        List<Option> reversible = new ArrayList<>();
        for (Option option : book.recipesFor(item)) {
            if (option.slots().isEmpty() || option.count() < 1) continue;
            boolean cyclic = option.slots().stream().anyMatch(slot -> slot.stream().allMatch(path::contains) || slot.contains(item));
            if (cyclic) continue;
            (reversible(option, item) ? reversible : candidates).add(option);
        }
        candidates.addAll(reversible);
        if (candidates.isEmpty()) return null;
        if (trials) for (Option option : candidates.subList(0, Math.min(MAX_TRIALS, candidates.size()))) {
            RecipePlanner trial = trial();
            trial.craft(item, need, option, new HashSet<>(path));
            if (trial.raw.isEmpty()) return option;
        }
        return candidates.getFirst();
    }

    private RecipePlanner trial() {
        return new RecipePlanner(book, stock, trialLevels - 1);
    }

    private boolean reversible(Option option, String item) {
        for (List<String> slot : option.slots())
            for (Option back : book.recipesFor(slot.getFirst()))
                if (back.slots().stream().anyMatch(other -> other.contains(item))) return true;
        return false;
    }

    /** The alternative with the most stock, else (with trials) the first that stock can make, else the first listed. */
    private String pick(List<String> slot, int amount, Set<String> path) {
        String best = slot.getFirst();
        for (String candidate : slot) if (stock.getOrDefault(candidate, 0) > stock.getOrDefault(best, 0)) best = candidate;
        if (!trials || stock.getOrDefault(best, 0) >= amount) return best;
        for (String candidate : slot.subList(0, Math.min(MAX_TRIALS, slot.size()))) {
            RecipePlanner trial = trial();
            trial.expand(candidate, amount, new HashSet<>(path));
            if (trial.raw.isEmpty()) return candidate;
        }
        return best;
    }

    private static String describe(Map<String, Integer> items) {
        StringBuilder text = new StringBuilder();
        items.forEach((item, count) -> text.append(text.isEmpty() ? "" : " + ").append(count).append(' ').append(KnowledgeQuery.shortId(item)));
        return text.toString();
    }

    /** Answer lines: steps, then the raw remainder or a ready note. */
    public static List<String> lines(Plan plan, boolean withStock) {
        List<String> lines = new ArrayList<>();
        if (withStock) lines.add(plan.readyNow() ? "craftable now from available stock" : "missing raw " + describe(plan.raw()));
        else if (!plan.raw().isEmpty()) lines.add("raw " + describe(plan.raw()));
        if (withStock && !plan.used().isEmpty()) lines.add("uses " + describe(plan.used()));
        lines.addAll(plan.steps());
        return lines;
    }
}
