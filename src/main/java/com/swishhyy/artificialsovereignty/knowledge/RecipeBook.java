package com.swishhyy.artificialsovereignty.knowledge;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The kingdom's permanent crafting memory: for each item, how it was actually made (or, failing that, what a recipe
 * lookup said). Filled only from real crafts and live recipe answers, never from the model's own claims. A grid
 * learned from a successful craft lets any job craft the item by name, with no model involved.
 */
public final class RecipeBook {
    public static final int MAX_RECIPES = 512;
    public static final int MAX_TEXT = 300;
    private static final String GRID = "grid=";
    private static final String LOOKED_UP = "looked up: ";

    private LinkedHashMap<String, String> recipes = new LinkedHashMap<>();

    private LinkedHashMap<String, String> recipes() {
        if (recipes == null) recipes = new LinkedHashMap<>();
        return recipes;
    }

    /** Records how {@code item} was made; returns true when this is new knowledge. A made recipe replaces a lookup. */
    public boolean learn(String item, String how) {
        if (item == null || item.isBlank() || how == null || how.isBlank()) return false;
        String text = how.length() > MAX_TEXT ? how.substring(0, MAX_TEXT) : how;
        String old = recipes().get(item);
        if (text.equals(old)) return false;
        // A grid that worked is kept over any later description of the same item.
        if (old != null && old.startsWith(GRID) && !text.startsWith(GRID)) return false;
        if (old == null && recipes().size() >= MAX_RECIPES) return false;
        recipes().put(item, text);
        return old == null || old.startsWith(LOOKED_UP);
    }

    /** Records a recipe lookup's answer, unless the item has already been made. */
    public void lookedUp(String item, String answer) {
        if (item == null || answer == null || recipes().containsKey(item) && !recipes().get(item).startsWith(LOOKED_UP)) return;
        learn(item, LOOKED_UP + answer.replace('\n', ' '));
    }

    /** The grid and size that crafted {@code item} before, or null. */
    public String[] grid(String item) {
        String how = recipes().get(item);
        if (how == null || !how.startsWith(GRID)) return null;
        int sizeAt = how.lastIndexOf(" size=");
        if (sizeAt < 0) return null;
        return new String[] {how.substring(GRID.length(), sizeAt), how.substring(sizeAt + 6).strip()};
    }

    public static String gridText(String grid, int size) {
        return GRID + grid + " size=" + size;
    }

    public Map<String, String> entries() {
        return java.util.Collections.unmodifiableMap(recipes());
    }

    /** Item names the kingdom can craft by name, then those only looked up, within {@code budget} characters. */
    public String render(int budget) {
        var made = new java.util.StringJoiner(", ");
        var looked = new java.util.StringJoiner(", ");
        recipes().forEach((item, how) -> (how.startsWith(LOOKED_UP) ? looked : made).add(item));
        if (made.length() == 0 && looked.length() == 0) return null;
        String text = (made.length() == 0 ? "" : "made before: " + made)
            + (looked.length() == 0 ? "" : (made.length() == 0 ? "" : "\n") + "looked up, not made yet: " + looked);
        return text.length() > budget ? text.substring(0, budget) : text;
    }
}
