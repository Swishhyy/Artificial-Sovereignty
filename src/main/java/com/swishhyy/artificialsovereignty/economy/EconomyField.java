package com.swishhyy.artificialsovereignty.economy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The "economy" decision field: currency, wages, department budgets and embargoes. Each present key replaces only what it names. */
public final class EconomyField implements DecisionField {
    public static final String NAME = "economy";
    /** An item ID, or "currency" for the kingdom's declared currency item. */
    public static final Pattern ITEM = Pattern.compile("currency|([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    public static final String CURRENCY_ALIAS = "currency";
    public static final Pattern SUBJECT = Pattern.compile("king:[a-zA-Z0-9_-]{1,40}|player:[a-zA-Z0-9_-]{1,36}");
    public static final int MAX_WAGE = 64;
    public static final int MAX_BUDGET = 4096;
    static final int MAX_BUDGET_ITEMS = 16;
    private static final Set<String> KEYS = Set.of("currency", "wages", "budgets", "embargo");
    private static final Set<String> CURRENCY_KEYS = Set.of("name", "item");
    private static final Set<String> WAGE_KEYS = Set.of("item", "count");

    public record WageOrder(String item, int count) {}

    /**
     * Parsed orders. {@code currencySet} with a null currency withdraws it; null maps or list mean the key was absent;
     * a null map value removes that department's wage or budget.
     */
    public record Orders(boolean currencySet, EconomyRecords.Currency currency, Map<String, WageOrder> wages,
                         Map<String, Map<String, Integer>> budgets, List<String> embargo) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"currency\":{\"name\":\"crown\",\"item\":\"minecraft:gold_nugget\"},\"wages\":{\"builders\":{\"item\":\"currency\",\"count\":2}},\n"
            + "  \"budgets\":{\"builders\":{\"minecraft:oak_planks\":64}},\"embargo\":[\"king:other\",\"player:Name\"]} (each key optional).\n"
            + "  currency: your named money is the physical backing item, nothing virtual (\"\" withdraws it). wages: daily pay per\n"
            + "  department (\"\" ends it), collected in person by collect_wages from treasury storage. budgets: once any exist, only\n"
            + "  budgeted departments may take budgeted items from storage of category \"treasury\", up to the daily amount. embargo:\n"
            + "  replaces your embargo list; offers, trades and deals with those subjects are refused without declaring hostility.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject economy = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(economy, KEYS, NAME);
        boolean currencySet = economy.has("currency");
        EconomyRecords.Currency currency = currencySet ? currency(economy.get("currency")) : null;
        Map<String, WageOrder> wages = economy.has("wages") ? departments(economy.get("wages"), "wages", EconomyField::wage) : null;
        Map<String, Map<String, Integer>> budgets = economy.has("budgets") ? departments(economy.get("budgets"), "budgets", EconomyField::budget) : null;
        List<String> embargo = null;
        if (economy.has("embargo")) {
            embargo = new ArrayList<>();
            for (JsonElement subject : JsonRead.array(economy.get("embargo"), NAME + ".embargo", EconomyRecords.MAX_EMBARGO)) {
                String text = JsonRead.matching(subject, NAME + ".embargo entry", SUBJECT);
                if (!embargo.contains(text)) embargo.add(text);
            }
        }
        return new Orders(currencySet, currency, wages, budgets, embargo);
    }

    private static EconomyRecords.Currency currency(JsonElement value) {
        if (JsonRead.isString(value) && value.getAsString().isEmpty()) return null;
        JsonObject currency = JsonRead.object(value, NAME + ".currency");
        JsonRead.onlyKeys(currency, CURRENCY_KEYS, NAME + ".currency");
        String item = JsonRead.matching(currency.get("item"), NAME + ".currency.item", ITEM);
        if (item.equals(CURRENCY_ALIAS)) throw new IllegalArgumentException(NAME + ".currency.item must be a real item ID");
        return new EconomyRecords.Currency(JsonRead.matching(currency.get("name"), NAME + ".currency.name", JsonRead.NAME), item);
    }

    private interface Reader<T> {
        T read(JsonElement value, String field);
    }

    private static <T> Map<String, T> departments(JsonElement value, String key, Reader<T> reader) {
        JsonObject departments = JsonRead.object(value, NAME + "." + key);
        Map<String, T> parsed = new LinkedHashMap<>();
        for (var entry : departments.entrySet()) {
            String field = NAME + "." + key + "." + entry.getKey();
            if (!JsonRead.NAME.matcher(entry.getKey()).matches()) throw new IllegalArgumentException("Invalid department " + entry.getKey());
            boolean remove = JsonRead.isString(entry.getValue()) && entry.getValue().getAsString().isEmpty();
            parsed.put(entry.getKey(), remove ? null : reader.read(entry.getValue(), field));
        }
        return parsed;
    }

    private static WageOrder wage(JsonElement value, String field) {
        JsonObject wage = JsonRead.object(value, field);
        JsonRead.onlyKeys(wage, WAGE_KEYS, field);
        return new WageOrder(JsonRead.matching(wage.get("item"), field + ".item", ITEM), JsonRead.integer(wage.get("count"), field + ".count", 1, MAX_WAGE));
    }

    private static Map<String, Integer> budget(JsonElement value, String field) {
        JsonObject budget = JsonRead.object(value, field);
        if (budget.size() > MAX_BUDGET_ITEMS) throw new IllegalArgumentException(field + " allows at most " + MAX_BUDGET_ITEMS + " items");
        Map<String, Integer> limits = new LinkedHashMap<>();
        for (var entry : budget.entrySet()) {
            if (!ITEM.matcher(entry.getKey()).matches()) throw new IllegalArgumentException(field + " has invalid item " + entry.getKey());
            limits.put(entry.getKey(), JsonRead.integer(entry.getValue(), field + "." + entry.getKey(), 1, MAX_BUDGET));
        }
        return limits;
    }
}
