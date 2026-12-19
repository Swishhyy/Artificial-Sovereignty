package com.swishhyy.artificialsovereignty.world.logistics;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.economy.EconomyField;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Applies "economy": currency, department wages and budgets (departments must exist), and the embargo list. */
public final class EconomyHandler implements DecisionHandler {
    private static final String DEPARTMENTS_FIELD = "departments";

    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        var kingdom = context.kingdom();
        EconomyField.Orders orders = EconomyField.parse(value);
        if (orders.currency() != null && !EconomySettings.active().allowCurrencies())
            throw new IllegalArgumentException("Currencies are disabled on this server");
        EconomyRecords.Currency currency = orders.currency() == null ? null
            : new EconomyRecords.Currency(orders.currency().name(), ItemNames.resolve(context, orders.currency().item()));
        Set<String> departments = departments(context);
        Map<String, EconomyRecords.Wage> wages = new LinkedHashMap<>();
        if (orders.wages() != null) orders.wages().forEach((department, wage) -> {
            if (wage == null) return;
            requireDepartment(departments, department);
            wages.put(department, new EconomyRecords.Wage(ItemNames.resolve(context, wage.item()), wage.count(), context.day()));
        });
        Map<String, Map<String, Integer>> budgets = new LinkedHashMap<>();
        if (orders.budgets() != null) orders.budgets().forEach((department, limits) -> {
            if (limits == null) return;
            requireDepartment(departments, department);
            Map<String, Integer> resolved = new LinkedHashMap<>();
            limits.forEach((item, limit) -> resolved.put(com.swishhyy.artificialsovereignty.construction.Materials.key(ItemNames.resolve(context, item)), limit));
            budgets.put(department, resolved);
        });
        return () -> {
            EconomyRecords economy = kingdom.economy();
            if (orders.currencySet()) economy.currency = currency;
            if (orders.wages() != null) orders.wages().forEach((department, wage) -> {
                if (wage == null) economy.wages.remove(department);
                else {
                    // A changed wage keeps the date pay started, so owed days are not reset by a raise.
                    EconomyRecords.Wage old = economy.wages.get(department);
                    EconomyRecords.Wage fresh = wages.get(department);
                    economy.wages.put(department, old == null ? fresh : new EconomyRecords.Wage(fresh.item(), fresh.count(), old.sinceDay()));
                }
            });
            if (orders.budgets() != null) orders.budgets().forEach((department, limits) -> {
                if (limits == null) economy.budgets.remove(department);
                else economy.budgets.put(department, budgets.get(department));
            });
            if (orders.embargo() != null) economy.embargo = new java.util.ArrayList<>(orders.embargo());
        };
    }

    /** Departments that exist once this decision applies. */
    private static Set<String> departments(DecisionContext context) {
        Set<String> names = new HashSet<>(context.kingdom().management == null ? Set.of() : context.kingdom().management.departments.keySet());
        var field = context.field(DEPARTMENTS_FIELD);
        if (field != null && field.isJsonObject())
            field.getAsJsonObject().entrySet().forEach(entry -> {
                if (entry.getValue().isJsonNull()) names.remove(entry.getKey());
                else names.add(entry.getKey());
            });
        return names;
    }

    private static void requireDepartment(Set<String> departments, String department) {
        if (!departments.contains(department))
            throw new IllegalArgumentException("Unknown department " + department + " (create it with the departments field)");
    }
}
