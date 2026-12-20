package com.swishhyy.artificialsovereignty.world.decision;

import com.swishhyy.artificialsovereignty.llm.AssignField;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.llm.TemplatesField;
import com.swishhyy.artificialsovereignty.navigation.PlacesField;
import com.swishhyy.artificialsovereignty.world.navigation.PlacesHandler;
import java.util.HashMap;
import java.util.Map;

/** World-side appliers for fields registered in {@link DecisionFields}. */
public final class DecisionHandlers {
    private static final Map<String, DecisionHandler> HANDLERS = new HashMap<>();

    static {
        register(AssignField.NAME, new AssignHandler());
        register(TemplatesField.NAME, new TemplatesHandler());
        register("justice", new com.swishhyy.artificialsovereignty.world.governance.JusticeHandler());
        register("treaties", new com.swishhyy.artificialsovereignty.world.governance.TreatyHandler());
        register(PlacesField.NAME, new PlacesHandler());
        register(com.swishhyy.artificialsovereignty.navigation.ShareGeographyField.NAME, new com.swishhyy.artificialsovereignty.world.navigation.ShareGeographyHandler());
        register("tasks", new com.swishhyy.artificialsovereignty.world.management.TasksDecision());
        register("departments", new com.swishhyy.artificialsovereignty.world.management.DepartmentsDecision());
        register(com.swishhyy.artificialsovereignty.military.MilitaryField.NAME, new com.swishhyy.artificialsovereignty.world.military.MilitaryHandler());
        register(com.swishhyy.artificialsovereignty.world.succession.SuccessionField.NAME, new com.swishhyy.artificialsovereignty.world.succession.SuccessionHandler());
        register("projects", new com.swishhyy.artificialsovereignty.world.construction.ProjectsHandler());
        register(com.swishhyy.artificialsovereignty.construction.ZonesField.NAME, new com.swishhyy.artificialsovereignty.world.construction.ZonesHandler());
        register(com.swishhyy.artificialsovereignty.construction.OutpostsField.NAME, new com.swishhyy.artificialsovereignty.world.construction.OutpostsHandler());
        register("storage", new com.swishhyy.artificialsovereignty.world.logistics.StorageHandler());
        register(com.swishhyy.artificialsovereignty.memory.RecallField.NAME, new com.swishhyy.artificialsovereignty.world.memory.RecallHandler());
        register(com.swishhyy.artificialsovereignty.memory.StandingsField.NAME, new com.swishhyy.artificialsovereignty.world.memory.StandingsHandler());
        register(com.swishhyy.artificialsovereignty.library.AdoptField.NAME, new com.swishhyy.artificialsovereignty.world.library.AdoptHandler());
        register(com.swishhyy.artificialsovereignty.identity.IdentityField.NAME, new com.swishhyy.artificialsovereignty.world.identity.IdentityHandler());
        register(com.swishhyy.artificialsovereignty.identity.CitizenNamesField.NAME, new com.swishhyy.artificialsovereignty.world.identity.CitizenNamesHandler());
        register(com.swishhyy.artificialsovereignty.players.ContractsField.NAME, new com.swishhyy.artificialsovereignty.world.players.ContractsHandler());
        register(com.swishhyy.artificialsovereignty.world.mining.SitesField.NAME, new com.swishhyy.artificialsovereignty.world.mining.SitesHandler());
        register(com.swishhyy.artificialsovereignty.logistics.RequestsField.NAME, new com.swishhyy.artificialsovereignty.world.logistics.RequestsHandler());
        register(com.swishhyy.artificialsovereignty.logistics.RoutesField.NAME, new com.swishhyy.artificialsovereignty.world.logistics.RoutesHandler());
        register(com.swishhyy.artificialsovereignty.economy.EconomyField.NAME, new com.swishhyy.artificialsovereignty.world.logistics.EconomyHandler());
        register(com.swishhyy.artificialsovereignty.economy.DealsField.NAME, new com.swishhyy.artificialsovereignty.world.logistics.DealsHandler());
        register(com.swishhyy.artificialsovereignty.farming.FieldsField.NAME, new com.swishhyy.artificialsovereignty.world.farming.FieldsHandler());
        register(com.swishhyy.artificialsovereignty.world.housing.AlarmField.NAME, new com.swishhyy.artificialsovereignty.world.housing.AlarmHandler());
        register(com.swishhyy.artificialsovereignty.planning.PlanField.NAME, new com.swishhyy.artificialsovereignty.world.planning.PlanHandler());
        register(com.swishhyy.artificialsovereignty.planning.LessonsField.NAME, new com.swishhyy.artificialsovereignty.world.planning.LessonsHandler());
        register(com.swishhyy.artificialsovereignty.military.DefendField.NAME, new com.swishhyy.artificialsovereignty.world.military.DefendHandler());
        register(com.swishhyy.artificialsovereignty.simulation.OfflineRecruitsField.NAME, new com.swishhyy.artificialsovereignty.world.simulation.OfflineRecruitsHandler());
        register(com.swishhyy.artificialsovereignty.management.EmergencyField.NAME, new com.swishhyy.artificialsovereignty.world.management.EmergencyDecision());
        register(com.swishhyy.artificialsovereignty.governance.CivicsField.NAME, new com.swishhyy.artificialsovereignty.world.governance.CivicsHandler());
        register(com.swishhyy.artificialsovereignty.players.PlayersField.NAME, new com.swishhyy.artificialsovereignty.world.players.PlayersHandler());
        register(com.swishhyy.artificialsovereignty.diplomacy.ForeignField.NAME, new com.swishhyy.artificialsovereignty.world.diplomacy.ForeignHandler());
        register(com.swishhyy.artificialsovereignty.world.settlement.SettleField.NAME, new com.swishhyy.artificialsovereignty.world.settlement.SettleHandler());
    }

    private DecisionHandlers() {}

    private static void register(String field, DecisionHandler handler) {
        if (DecisionFields.get(field) == null) throw new IllegalStateException("Decision field not registered: " + field);
        if (HANDLERS.put(field, handler) != null) throw new IllegalStateException("Duplicate handler " + field);
    }

    public static DecisionHandler get(String field) {
        return HANDLERS.get(field);
    }
}
