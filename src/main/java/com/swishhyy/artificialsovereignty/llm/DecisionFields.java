package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.navigation.PlacesField;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Registry of decision fields added beyond the original schema in {@link KingDecision}. */
public final class DecisionFields {
    private static final Map<String, DecisionField> FIELDS = new LinkedHashMap<>();

    static {
        register(new AssignField());
        register(new TemplatesField());
        register(new com.swishhyy.artificialsovereignty.governance.JusticeField());
        register(new com.swishhyy.artificialsovereignty.governance.TreatiesField());
        register(new PlacesField());
        register(new com.swishhyy.artificialsovereignty.navigation.ShareGeographyField());
        register(new com.swishhyy.artificialsovereignty.management.TasksField());
        register(new com.swishhyy.artificialsovereignty.management.DepartmentsField());
        register(new com.swishhyy.artificialsovereignty.military.MilitaryField());
        register(new com.swishhyy.artificialsovereignty.world.succession.SuccessionField());
        register(new com.swishhyy.artificialsovereignty.construction.ProjectsField());
        register(new com.swishhyy.artificialsovereignty.construction.ZonesField());
        register(new com.swishhyy.artificialsovereignty.construction.OutpostsField());
        register(new com.swishhyy.artificialsovereignty.logistics.StorageField());
        register(new com.swishhyy.artificialsovereignty.memory.RecallField());
        register(new com.swishhyy.artificialsovereignty.memory.StandingsField());
        register(new com.swishhyy.artificialsovereignty.library.AdoptField());
        register(new com.swishhyy.artificialsovereignty.identity.IdentityField());
        register(new com.swishhyy.artificialsovereignty.identity.CitizenNamesField());
        register(new com.swishhyy.artificialsovereignty.players.ContractsField());
        register(new com.swishhyy.artificialsovereignty.world.mining.SitesField());
        register(new com.swishhyy.artificialsovereignty.logistics.RequestsField());
        register(new com.swishhyy.artificialsovereignty.logistics.RoutesField());
        register(new com.swishhyy.artificialsovereignty.economy.EconomyField());
        register(new com.swishhyy.artificialsovereignty.economy.DealsField());
        register(new com.swishhyy.artificialsovereignty.farming.FieldsField());
        register(new com.swishhyy.artificialsovereignty.world.housing.AlarmField());
        register(new com.swishhyy.artificialsovereignty.simulation.OfflineRecruitsField());
        register(new com.swishhyy.artificialsovereignty.management.EmergencyField());
        register(new com.swishhyy.artificialsovereignty.planning.PlanField());
        register(new com.swishhyy.artificialsovereignty.planning.LessonsField());
        register(new com.swishhyy.artificialsovereignty.military.DefendField());
        register(new com.swishhyy.artificialsovereignty.governance.CivicsField());
        register(new com.swishhyy.artificialsovereignty.players.PlayersField());
        register(new com.swishhyy.artificialsovereignty.diplomacy.ForeignField());
        register(new com.swishhyy.artificialsovereignty.world.settlement.SettleField());
    }

    private DecisionFields() {}

    private static void register(DecisionField field) {
        if (FIELDS.put(field.name(), field) != null) throw new IllegalStateException("Duplicate decision field " + field.name());
    }

    public static DecisionField get(String name) {
        return FIELDS.get(name);
    }

    public static Collection<DecisionField> all() {
        return Collections.unmodifiableCollection(FIELDS.values());
    }

    public static String reference() {
        StringBuilder text = new StringBuilder();
        for (DecisionField field : FIELDS.values()) text.append("- \"").append(field.name()).append("\": ").append(field.reference()).append('\n');
        return text.toString();
    }
}
