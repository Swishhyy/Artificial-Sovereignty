package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.memory.Chronicle;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent per-world data; entity inventory remains in Minecraft's entity save. */
public final class KingdomState {
    public String kingUuid;
    public String kingDimension = "minecraft:overworld";
    /** Where the King was last seen loaded; his chunks are kept loaded there so he wakes after a restart. */
    public com.swishhyy.artificialsovereignty.world.loading.LastSeen kingSeen;
    public Map<String, Barter> offers = new HashMap<>();
    public String objective = "";
    public String memory = "";
    public Chronicle chronicle = new Chronicle();
    public String knowledgeNotes = "";
    public boolean collapsed;
    public long lastUpkeepDay = -1;
    public long nextReviewTick;
    public int generation = 1;
    /** Kings lost before the kingdom founded a claim or gained a citizen; each one is replaced, up to a limit. */
    public int failedStarts;
    /** Tick each failure text was last journaled for any citizen, so a failure many citizens share is written once. */
    public transient java.util.Map<String, Integer> failureJournaled = new java.util.HashMap<>();
    public int centerX, centerZ;
    public boolean claimEstablished;
    /** Game time of the last theft from the kingdom's containers (0: none) and the thief's name when a citizen saw it. */
    public long lastTheftTick;
    public String lastThief;
    /** Retaliations per player today and where players were last seen; null until first needed. */
    public com.swishhyy.artificialsovereignty.governance.RetaliationLog retaliation;
    public boolean successionPending;
    public int startingRecruitRemaining;
    public int startingRecruitAttempts;
    public Government government = new Government();
    public Map<String, com.swishhyy.artificialsovereignty.behavior.Blueprint> blueprints = new HashMap<>();
    public Map<String, String> members = new HashMap<>();
    public Map<String, Long> taxPaidDay = new HashMap<>();
    public Map<String, BehaviorMachine> templates = new HashMap<>();
    public Map<String, WorkReport> reports = new HashMap<>();
    public TemplateHistory templateHistory = new TemplateHistory();
    public List<CitizenState> workers = new ArrayList<>();
    /** The King's standing plan ("plan" field); null when none. */
    public com.swishhyy.artificialsovereignty.planning.Plan plan;
    /** The administrator's order in force until replaced or cleared; null when none. */
    public String decree;
    /** One-line lessons the King wrote ("lessons" field), oldest first; null in older saves. */
    public List<String> lessons;
    /** Mob types members attack on sight ("defend" field); null in older saves. */
    public java.util.Set<String> defendAgainst;
    /** Null in saves from before geography existed; use {@link GeographyMemory#of}. */
    public GeographyMemory geography = new GeographyMemory();
    public CitizenState kingBehavior = new CitizenState();
    public transient long lastIncidentTick = -10000;
    public transient boolean requestPending;
    /** Players' words that met a busy King, sent in order as soon as it can think. Not saved. */
    public record HeldSpeech(java.util.UUID player, String reason) {}
    private transient java.util.ArrayDeque<HeldSpeech> heldSpeech;

    public static final int MAX_HELD_SPEECH = 8;

    public java.util.ArrayDeque<HeldSpeech> heldSpeech() {
        if (heldSpeech == null) heldSpeech = new java.util.ArrayDeque<>();
        return heldSpeech;
    }

    /** Queues a player's words: their newer message replaces an older waiting one, and the oldest goes when full. */
    public void holdSpeech(java.util.UUID player, String reason) {
        var held = heldSpeech();
        held.removeIf(waiting -> waiting.player().equals(player));
        if (held.size() >= MAX_HELD_SPEECH) held.pollFirst();
        held.addLast(new HeldSpeech(player, reason));
    }
    public transient long lastRequestTick = -10000;
    /** Population and belongings at the last strategic review, to notice reviews that changed nothing. */
    public transient String lastProgressSignature;
    public transient int unchangedReviews;
    public int requests;
    public int failedRequests;
    public long promptCharacters;
    public long responseCharacters;
    public long inputTokens, outputTokens;
    public int tokenReportedRequests;
    public com.swishhyy.artificialsovereignty.llm.ProviderUsage providerUsage = new com.swishhyy.artificialsovereignty.llm.ProviderUsage();
    public final List<String> inbox = new ArrayList<>();

    /** Saves from before template history load it as null. */
    public TemplateHistory templateHistory() {
        if (templateHistory == null) templateHistory = new TemplateHistory();
        return templateHistory;
    }

    public com.swishhyy.artificialsovereignty.governance.CivicRecords civic = new com.swishhyy.artificialsovereignty.governance.CivicRecords();

    /** Older saves may hold null here; records start empty rather than failing. */
    public com.swishhyy.artificialsovereignty.governance.CivicRecords civic() {
        if (civic == null) civic = new com.swishhyy.artificialsovereignty.governance.CivicRecords();
        return civic;
    }

    /** Optional task board and departments; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.management.Management management;

    public com.swishhyy.artificialsovereignty.management.Management management() {
        if (management == null) management = new com.swishhyy.artificialsovereignty.management.Management();
        return management;
    }

    /** Squads, war declarations and combat records; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.military.Military military;

    public com.swishhyy.artificialsovereignty.military.Military military() {
        if (military == null) military = new com.swishhyy.artificialsovereignty.military.Military();
        return military;
    }

    /** Designated heir and interregnum progress; null in saves made before configurable succession. */
    public com.swishhyy.artificialsovereignty.world.succession.SuccessionRecord succession;

    public com.swishhyy.artificialsovereignty.world.succession.SuccessionRecord succession() {
        if (succession == null) succession = new com.swishhyy.artificialsovereignty.world.succession.SuccessionRecord();
        return succession;
    }

    /** Construction projects and registered storage; null in saves made before they existed. */
    public com.swishhyy.artificialsovereignty.construction.ConstructionRecords construction;

    public com.swishhyy.artificialsovereignty.construction.ConstructionRecords construction() {
        if (construction == null) construction = new com.swishhyy.artificialsovereignty.construction.ConstructionRecords();
        return construction;
    }

    /** Bed census and housing problems; null in saves made before housing checks existed. */
    public com.swishhyy.artificialsovereignty.world.housing.HousingRecord housing;

    public com.swishhyy.artificialsovereignty.world.housing.HousingRecord housing() {
        if (housing == null) housing = new com.swishhyy.artificialsovereignty.world.housing.HousingRecord();
        return housing;
    }

    /** Layered event memory; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.memory.KingdomMemory eventMemory;

    public com.swishhyy.artificialsovereignty.memory.KingdomMemory eventMemory() {
        if (eventMemory == null) eventMemory = new com.swishhyy.artificialsovereignty.memory.KingdomMemory();
        return eventMemory;
    }
    /** Name and colors the King chose; null until it chooses (and in older saves), which keeps vanilla-style defaults. */
    public com.swishhyy.artificialsovereignty.identity.KingdomIdentity identity;

    /** Contracts posted for players; null in saves made before contracts existed. */
    public com.swishhyy.artificialsovereignty.players.ContractBoard contracts;

    public com.swishhyy.artificialsovereignty.players.ContractBoard contracts() {
        if (contracts == null) contracts = new com.swishhyy.artificialsovereignty.players.ContractBoard();
        return contracts;
    }

    /** Named fields, farm production history and livestock census; null in saves made before farming records existed. */
    public com.swishhyy.artificialsovereignty.farming.FarmingRecord farming;

    public com.swishhyy.artificialsovereignty.farming.FarmingRecord farming() {
        if (farming == null) farming = new com.swishhyy.artificialsovereignty.farming.FarmingRecord();
        return farming;
    }

    /** Portals the kingdom has lit, found or travelled through; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.world.dimensions.PortalMemory portals;
    /** The King's own permanent record of friends, enemies and debts; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.knowledge.RecipeBook recipeBook;

    /** Permanent crafting memory; older saves have none. */
    public com.swishhyy.artificialsovereignty.knowledge.RecipeBook recipeBook() {
        if (recipeBook == null) recipeBook = new com.swishhyy.artificialsovereignty.knowledge.RecipeBook();
        return recipeBook;
    }

    public com.swishhyy.artificialsovereignty.memory.Standings standings;

    public com.swishhyy.artificialsovereignty.memory.Standings standings() {
        if (standings == null) standings = new com.swishhyy.artificialsovereignty.memory.Standings();
        return standings;
    }

    public com.swishhyy.artificialsovereignty.world.dimensions.PortalMemory portals() {
        if (portals == null) portals = new com.swishhyy.artificialsovereignty.world.dimensions.PortalMemory();
        return portals;
    }

    /** Designated mines, quarries and other extraction sites; null in saves made before it existed. Use ExtractionSites.of. */
    public com.swishhyy.artificialsovereignty.world.mining.ExtractionSites extraction;

    /** Material requests, routes, currency, wages, budgets, trade statistics and deals; null in older saves. */
    public com.swishhyy.artificialsovereignty.economy.EconomyRecords economy;

    public com.swishhyy.artificialsovereignty.economy.EconomyRecords economy() {
        if (economy == null) economy = new com.swishhyy.artificialsovereignty.economy.EconomyRecords();
        return economy;
    }

    /** Facts the kingdom looked up; null in saves made before the ledger existed. */
    public com.swishhyy.artificialsovereignty.knowledge.KnowledgeLedger knowledgeLedger;

    public com.swishhyy.artificialsovereignty.knowledge.KnowledgeLedger knowledgeLedger() {
        if (knowledgeLedger == null) knowledgeLedger = new com.swishhyy.artificialsovereignty.knowledge.KnowledgeLedger();
        return knowledgeLedger;
    }

    /** Measured production rates, estimated (pending) and settled offline transactions; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.simulation.SimulationLedger simulation;

    public com.swishhyy.artificialsovereignty.simulation.SimulationLedger simulation() {
        if (simulation == null) simulation = new com.swishhyy.artificialsovereignty.simulation.SimulationLedger();
        return simulation;
    }

    /** Player petitions, agreements, contract progress and foreign affairs; null in saves made before they existed. */
    public com.swishhyy.artificialsovereignty.diplomacy.Relations relations;

    public com.swishhyy.artificialsovereignty.diplomacy.Relations relations() {
        if (relations == null) relations = new com.swishhyy.artificialsovereignty.diplomacy.Relations();
        return relations;
    }

    /** Directions thrown eyes of ender were seen to fly; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.world.dimensions.EyeBearings eyeBearings;

    public com.swishhyy.artificialsovereignty.world.dimensions.EyeBearings eyeBearings() {
        if (eyeBearings == null) eyeBearings = new com.swishhyy.artificialsovereignty.world.dimensions.EyeBearings();
        return eyeBearings;
    }

    /** Scouting before the claim is founded; null in saves founded at spawn, which never scout. */
    public com.swishhyy.artificialsovereignty.world.settlement.SettlementRecord settlement;

    /** True while the King scouts and its claim is not founded yet. */
    public boolean scouting() {
        return settlement != null && settlement.scouting;
    }

    /** Recent harm and deaths by cause; null in saves made before it existed. */
    public com.swishhyy.artificialsovereignty.world.survival.SurvivalLedger survival;

    public com.swishhyy.artificialsovereignty.world.survival.SurvivalLedger survival() {
        if (survival == null) survival = new com.swishhyy.artificialsovereignty.world.survival.SurvivalLedger();
        return survival;
    }

    /** What would stop a recruitment now: empty when the King could recruit, null until first checked; recomputed on housing checks. */
    public transient String recruitmentBlocker;
}
