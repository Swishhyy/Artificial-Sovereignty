package com.swishhyy.artificialsovereignty.economy;

import java.util.LinkedHashMap;
import java.util.Map;

/** Basic survival knowledge. Recipes specify quantities, not goals or progression. */
public final class SurvivalRecipes {
    public record Recipe(Map<String, Integer> inputs, int output, boolean table) {}
    public static final Map<String, Recipe> RECIPES = create();
    private SurvivalRecipes() {}

    private static Map<String, Recipe> create() {
        var recipes = new LinkedHashMap<String, Recipe>();
        for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"}) {
            recipes.put(wood + "_planks", new Recipe(Map.of(wood + "_log", 1), 4, false));
        }
        recipes.put("stick", new Recipe(Map.of("oak_planks", 2), 4, false));
        recipes.put("crafting_table", new Recipe(Map.of("oak_planks", 4), 1, false));
        recipes.put("bread", new Recipe(Map.of("wheat", 3), 1, true));
        recipes.put("torch", new Recipe(Map.of("coal", 1, "stick", 1), 4, false));
        recipes.put("chest", new Recipe(Map.of("oak_planks", 8), 1, true));
        recipes.put("furnace", new Recipe(Map.of("cobblestone", 8), 1, true));
        recipes.put("white_bed", new Recipe(Map.of("white_wool", 3, "oak_planks", 3), 1, true));
        for (String material : new String[]{"wooden", "stone", "iron", "diamond"}) {
            String ingredient = switch (material) {
                case "wooden" -> "oak_planks";
                case "stone" -> "cobblestone";
                case "iron" -> "iron_ingot";
                default -> "diamond";
            };
            for (String tool : new String[]{"pickaxe", "axe", "hoe", "shovel", "sword"}) {
                int count = switch (tool) {
                    case "shovel" -> 1;
                    case "hoe", "sword" -> 2;
                    default -> 3;
                };
                recipes.put(material + "_" + tool, new Recipe(Map.of(ingredient, count, "stick", tool.equals("sword") ? 1 : 2), 1, true));
            }
        }
        return Map.copyOf(recipes);
    }
}
