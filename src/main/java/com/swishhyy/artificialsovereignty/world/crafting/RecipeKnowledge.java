package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.knowledge.RecipePlanner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Answers prefixed knowledge queries from the server's live recipe manager and block properties,
 * so data packs and mods are reflected. Read-only; runs on the server thread during a decision.
 */
public final class RecipeKnowledge {
    private static final int MAX_TOOLS = 12;
    private static final int TICKS_PER_SECOND = 20;
    private static final int INVENTORY_GRID = 2;

    private RecipeKnowledge() {}

    /** A recipe reduced to plain facts: where it is made, what it takes and what it yields. */
    private record Described(String station, Item output, int count, List<Ingredient> ingredients, String inputs) {
        String line() {
            return station + ": " + inputs + " -> " + count + " " + KnowledgeQuery.shortId(RegistryIds.of(output));
        }
    }

    /** Answers a recipe, uses, workstation or tool query; IllegalArgumentException for unknown IDs. */
    public static String answer(MinecraftServer server, KnowledgeQuery query, String term) {
        return switch (query.kind()) {
            case RECIPE -> recipes(server, term, RegistryIds.item(query.subject()));
            case USES -> uses(server, term, RegistryIds.item(query.subject()));
            case WORKSTATION -> stations(server, term, RegistryIds.item(query.subject()));
            case TOOL -> tools(term, RegistryIds.block(query.subject()));
            default -> throw new IllegalArgumentException("not a recipe query");
        };
    }

    /** A production plan for one {@code item}; with stock it reports what is missing and what it uses. */
    public static String plan(MinecraftServer server, String term, String item, Map<String, Integer> stock, boolean againstStock) {
        String id = RegistryIds.of(RegistryIds.item(item));
        Map<String, List<RecipePlanner.Option>> book = new HashMap<>();
        all(server).forEach(recipe -> book.computeIfAbsent(RegistryIds.of(recipe.output()), key -> new ArrayList<>())
            .add(new RecipePlanner.Option(recipe.station(), recipe.count(), recipe.ingredients().stream()
                .map(ingredient -> ingredient.items().map(holder -> RegistryIds.of(holder.value())).toList())
                .filter(alternatives -> !alternatives.isEmpty()).toList())));
        var plan = RecipePlanner.plan(id, 1, output -> book.getOrDefault(output, List.of()), stock);
        return KnowledgeQuery.answer(term, RecipePlanner.lines(plan, againstStock), "");
    }

    /** Workstations with a recipe that makes {@code item}, e.g. crafting_table or furnace; empty when nothing makes it. */
    public static List<String> stationsMaking(MinecraftServer server, Item item) {
        return all(server).filter(recipe -> recipe.output() == item).map(Described::station).distinct().sorted().toList();
    }

    private static String recipes(MinecraftServer server, String term, Item item) {
        List<String> lines = all(server).filter(recipe -> recipe.output() == item)
            .map(Described::line).sorted().toList();
        return KnowledgeQuery.answer(term, lines, "no recipe produces it; it must be gathered, mined, traded or dropped");
    }

    private static String uses(MinecraftServer server, String term, Item item) {
        ItemStack probe = new ItemStack(item);
        List<String> lines = all(server).filter(recipe -> recipe.ingredients().stream().anyMatch(i -> i.test(probe)))
            .map(recipe -> recipe.station() + " -> " + KnowledgeQuery.shortId(RegistryIds.of(recipe.output())))
            .distinct().sorted().toList();
        return KnowledgeQuery.answer(term, lines, "no recipe consumes it");
    }

    private static String stations(MinecraftServer server, String term, Item item) {
        List<String> lines = all(server).filter(recipe -> recipe.output() == item).map(Described::station).distinct().sorted().toList();
        return KnowledgeQuery.answer(term, lines, "no workstation makes it");
    }

    private static String tools(String term, Block block) {
        var state = block.defaultBlockState();
        float hardness = block.defaultDestroyTime();
        boolean needsTool = state.requiresCorrectToolForDrops();
        List<String> lines = new ArrayList<>();
        lines.add(hardness < 0 ? "unbreakable" : "hardness " + hardness);
        lines.add(needsTool ? "drops only with a correct tool" : "drops with any tool or by hand");
        record Tool(String id, float speed) {}
        List<Tool> tools = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!item.components().has(DataComponents.TOOL)) continue;
            ItemStack stack = new ItemStack(item);
            float speed = stack.getDestroySpeed(state);
            boolean counts = needsTool ? stack.isCorrectToolForDrops(state) : speed > 1;
            if (counts) tools.add(new Tool(KnowledgeQuery.shortId(RegistryIds.of(item)), speed));
        }
        tools.sort(Comparator.comparingDouble(Tool::speed).thenComparing(Tool::id));
        String label = needsTool ? "harvested by " : "faster with ";
        tools.stream().limit(MAX_TOOLS).forEach(tool -> lines.add(label + tool.id() + " (speed " + tool.speed() + ")"));
        if (tools.size() > MAX_TOOLS) lines.add((tools.size() - MAX_TOOLS) + " more tools");
        return KnowledgeQuery.answer(term, lines, "");
    }

    private static java.util.stream.Stream<Described> all(MinecraftServer server) {
        return server.getRecipeManager().getRecipes().stream()
            .map(holder -> describe(holder.value())).flatMap(Optional::stream);
    }

    private static Optional<Described> describe(Recipe<?> recipe) {
        if (recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace() || recipe.display().isEmpty())
            return Optional.empty();
        SlotDisplay result = recipe.display().getFirst().result();
        Item output;
        int count;
        if (result instanceof SlotDisplay.ItemSlotDisplay single) {
            output = single.item().value();
            count = 1;
        } else if (result instanceof SlotDisplay.ItemStackSlotDisplay stack) {
            output = stack.stack().item().value();
            count = stack.stack().count();
        } else return Optional.empty();
        List<Ingredient> ingredients = recipe.placementInfo().ingredients();
        String inputs = recipe instanceof ShapedRecipe shaped ? grid(shaped) : ingredients.stream()
            .map(RecipeKnowledge::alternatives).collect(Collectors.joining(" + "));
        return Optional.of(new Described(station(recipe, ingredients.size()), output, count, ingredients, inputs));
    }

    private static String station(Recipe<?> recipe, int ingredientCount) {
        var type = recipe.getType();
        String station;
        if (type == RecipeType.CRAFTING) {
            boolean small = recipe instanceof ShapedRecipe shaped
                ? shaped.getWidth() <= INVENTORY_GRID && shaped.getHeight() <= INVENTORY_GRID
                : ingredientCount <= INVENTORY_GRID * INVENTORY_GRID;
            station = small ? "craft 2x2" : "craft 3x3 at crafting_table";
        } else if (type == RecipeType.SMELTING) station = "furnace";
        else if (type == RecipeType.BLASTING) station = "blast_furnace";
        else if (type == RecipeType.SMOKING) station = "smoker";
        else if (type == RecipeType.CAMPFIRE_COOKING) station = "campfire";
        else if (type == RecipeType.STONECUTTING) station = "stonecutter";
        else if (type == RecipeType.SMITHING) station = "smithing_table";
        else station = BuiltInRegistries.RECIPE_TYPE.getKey(type).getPath();
        if (recipe instanceof AbstractCookingRecipe cooking)
            station += " " + cooking.cookingTime() / (float) TICKS_PER_SECOND + "s";
        return station;
    }

    /** Shaped recipes are padded to the craft primitive's square grid; the King picks one alternative per cell. */
    private static String grid(ShapedRecipe shaped) {
        var cells = shaped.getIngredients();
        int size = Math.max(INVENTORY_GRID, Math.max(shaped.getWidth(), shaped.getHeight()));
        List<String> grid = new ArrayList<>();
        for (int row = 0; row < size; row++)
            for (int column = 0; column < size; column++)
                grid.add(row < shaped.getHeight() && column < shaped.getWidth()
                    ? cells.get(row * shaped.getWidth() + column).map(RecipeKnowledge::alternatives).orElse("-") : "-");
        return "size=" + size + " grid=" + String.join(",", grid);
    }

    private static String alternatives(Ingredient ingredient) {
        return KnowledgeQuery.alternatives(ingredient.items().map(holder -> RegistryIds.of(holder.value())).toList());
    }
}
