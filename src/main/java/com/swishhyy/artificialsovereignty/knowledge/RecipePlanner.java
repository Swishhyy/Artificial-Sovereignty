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
 * nugget) are used only when nothing else makes it. Minecraft-free; the live book is supplied.
 */
public final class RecipePlanner {
    public static final int MAX_DEPTH = 6;
    public static final int MAX_QUANTITY = 4096;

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

    private RecipePlanner(Book book, Map<String, Integer> available) {
        this.book = book;
        this.stock = new LinkedHashMap<>(available);
    }

    public static Plan plan(String item, int quantity, Book book, Map<String, Integer> available) {
        if (quantity < 1 || quantity > MAX_QUANTITY) throw new IllegalArgumentException("quantity must be 1-" + MAX_QUANTITY);
        RecipePlanner planner = new RecipePlanner(book, available);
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
        Option option = path.size() >= MAX_DEPTH || path.contains(item) ? null : choose(item, path);
        if (option == null) {
            raw.merge(item, need, Integer::sum);
            return;
        }
        int crafts = (need + option.count() - 1) / option.count();
        Map<String, Integer> inputs = new TreeMap<>();
        for (List<String> slot : option.slots()) inputs.merge(pick(slot), crafts, Integer::sum);
        path.add(item);
        inputs.forEach((input, amount) -> expand(input, amount, path));
        path.remove(item);
        steps.add(option.station() + ": " + crafts + "x -> " + crafts * option.count() + " " + KnowledgeQuery.shortId(item)
            + " from " + describe(inputs));
        int surplus = crafts * option.count() - need;
        if (surplus > 0) stock.merge(item, surplus, Integer::sum);
    }

    /** First option without a cycle, preferring ones that are not a packed or unpacked form of the item. */
    private Option choose(String item, Set<String> path) {
        Option fallback = null;
        for (Option option : book.recipesFor(item)) {
            if (option.slots().isEmpty() || option.count() < 1) continue;
            boolean cyclic = option.slots().stream().anyMatch(slot -> slot.stream().allMatch(path::contains) || slot.contains(item));
            if (cyclic) continue;
            if (!reversible(option, item)) return option;
            if (fallback == null) fallback = option;
        }
        return fallback;
    }

    private boolean reversible(Option option, String item) {
        for (List<String> slot : option.slots())
            for (Option back : book.recipesFor(pick(slot)))
                if (back.slots().stream().anyMatch(other -> other.contains(item))) return true;
        return false;
    }

    /** The alternative with the most stock, else the first listed. */
    private String pick(List<String> slot) {
        String best = slot.getFirst();
        for (String candidate : slot) if (stock.getOrDefault(candidate, 0) > stock.getOrDefault(best, 0)) best = candidate;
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
