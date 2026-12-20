package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.economy.SurvivalRecipes;
import com.swishhyy.artificialsovereignty.knowledge.RecipeBook;
import java.util.Map;

/** Turns a successful crafting step into a recipe-book entry, from the step's own arguments (what really worked). */
public final class RecipeMemory {
    private RecipeMemory() {}

    /** The new entry's description, or null when the step was not crafting or taught nothing new. */
    public static String learn(RecipeBook book, String action, Map<String, String> args) {
        String item = plain(args.get("item"));
        return switch (action) {
            case "craft" -> {
                if (item == null) yield null;
                String how;
                if (args.containsKey("grid")) how = RecipeBook.gridText(args.get("grid"), Integer.parseInt(args.getOrDefault("size", "3")));
                else {
                    var recipe = SurvivalRecipes.RECIPES.get(item);
                    if (recipe == null) yield null;
                    how = "craft item=" + item + ": " + recipe.output() + " from " + recipe.inputs()
                        + (recipe.table() ? " at a crafting_table" : " (no table needed)");
                }
                yield book.learn(item, how) ? item + ": " + how : null;
            }
            case "stonecut" -> {
                String output = plain(args.get("output"));
                String how = "stonecut item=" + item + " output=" + output + " at a stonecutter";
                yield output != null && book.learn(output, how) ? output + ": " + how : null;
            }
            case "smith" -> {
                String base = plain(args.get("base"));
                String how = "smith base=" + base + " template=" + plain(args.get("template")) + " addition=" + plain(args.get("addition"))
                    + " at a smithing_table";
                yield base != null && book.learn(base + " upgrade", how) ? base + " upgrade: " + how : null;
            }
            default -> null;
        };
    }

    private static String plain(String id) {
        if (id == null || id.isBlank()) return null;
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }
}
