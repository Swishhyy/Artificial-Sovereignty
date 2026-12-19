package com.swishhyy.artificialsovereignty.players;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyTerms;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.PlayerLedger;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What one player may see of one kingdom: its public face plus that player's own standing,
 * records and conversation. Never other players' records, inventories, provider data or the
 * King's private memory. Sent as JSON to the player's kingdom screen, or as chat text.
 */
public record PlayerView(String kingdom, String title, List<Section> sections) {
    public static final int MAX_JSON = 30_000;
    public static final int MAX_LINE = 240;
    public static final int MAX_LINES_PER_SECTION = 24;
    private static final Gson GSON = new Gson();

    public record Section(String title, List<String> lines) {}

    /** Who is asking, and the facts the world side knows only at request time. */
    public record Viewer(String name, String uuid, long day) {}

    public static PlayerView build(String id, KingdomState state, Viewer viewer) {
        PlayerRelations relations = state.relations().players();
        ForeignAffairs foreign = state.relations().foreign();
        String name = state.identity != null && state.identity.name != null ? state.identity.name
            : state.government.name.isBlank() ? id : state.government.name;
        List<Section> sections = new ArrayList<>();
        sections.add(section("Identity and ruler", List.of(
            "Kingdom " + name + " (" + id + ")" + (state.collapsed ? ", collapsed" : ""),
            "Ruled by King " + (state.kingUuid == null ? id : com.swishhyy.artificialsovereignty.identity.PersonalNames.of(state.kingUuid,
                state.kingBehavior == null ? null : state.kingBehavior.givenName)) + ", sovereign #" + state.generation,
            "Government: " + or(state.government.name, "unnamed"), "Constitution: " + or(state.government.constitution, "none"),
            "Banner: " + (state.identity == null || state.identity.banner == null ? "none" : state.identity.banner),
            "Customs: " + (state.identity == null || state.identity.customs == null || state.identity.customs.isEmpty() ? "none"
                : String.join("; ", state.identity.customs)))));
        List<String> laws = new ArrayList<>();
        state.government.laws.forEach((law, text) -> laws.add(law + ": " + text
            + (state.government.enforcement.containsKey(law) ? " [on " + state.government.enforcement.get(law).event()
            + ": " + state.government.enforcement.get(law).response() + "]" : "")));
        sections.add(section("Laws", laws.isEmpty() ? List.of("No laws.") : laws));
        sections.add(section("Your standing", standing(state, viewer)));
        sections.add(section("Citizenship and office", citizenship(state, relations, viewer)));
        sections.add(section("Taxes", List.of(state.government.taxBread <= 0 ? "No member tax."
            : "Members may pay " + state.government.taxBread + " bread a day (\"@" + id + " pay tax\" beside the King); "
            + (state.taxPaidDay.getOrDefault(viewer.name(), -1L) == viewer.day() ? "you paid today." : "not paid today."))));
        List<String> offers = new ArrayList<>();
        Map<String, ?> standingOffers = state.offers;
        for (var offer : standingOffers.entrySet())
            offers.add(offer.getKey() + ": " + offer.getValue() + " (\"@" + id + " trade " + offer.getKey() + "\")");
        sections.add(section("Standing offers", offers.isEmpty() ? List.of("None.") : offers));
        sections.add(section("Contracts", contracts(state, relations, viewer)));
        sections.add(section("Your petitions", relations.petitions.of(viewer.uuid()).stream().map(Petition::toString).toList()));
        Conversations.Log log = relations.conversations.of(viewer.uuid());
        sections.add(section("Warnings", log == null || log.warnings.isEmpty() ? List.of("None.") : log.warnings));
        sections.add(section("Diplomacy", diplomacy(id, state, relations, foreign, viewer)));
        sections.add(section("Proclamations", relations.announcements.isEmpty() ? List.of("None.") : relations.announcements));
        sections.add(section("Conversation", log == null || log.lines.isEmpty() ? List.of("Nothing yet. Speak with \"@" + id + " <words>\".") : log.lines));
        return new PlayerView(id, name, sections);
    }

    private static List<String> standing(KingdomState state, Viewer viewer) {
        List<String> lines = new ArrayList<>();
        Justice justice = state.civic().justice;
        Justice.CriminalRecord record = justice.get(viewer.uuid());
        lines.add("Stance toward you: " + state.government.playerStance(viewer.name(), viewer.uuid()));
        lines.add(record == null || record.total == 0 ? "No offenses." : record.total + " offenses " + record.lawCounts);
        if (justice.wanted(viewer.uuid(), viewer.day())) lines.add("Wanted until day " + record.wantedUntilDay);
        if (justice.fineOwed(viewer.uuid()) > 0) lines.add("Fine owed: " + justice.fineOwed(viewer.uuid()) + " bread");
        PlayerLedger.PlayerRecord ledger = state.civic().reputation.get(viewer.uuid());
        if (ledger != null) lines.add("What the kingdom has recorded about you: " + ledger.counts);
        return lines;
    }

    private static List<String> citizenship(KingdomState state, PlayerRelations relations, Viewer viewer) {
        List<String> lines = new ArrayList<>();
        lines.add("Membership: " + state.members.getOrDefault(viewer.name(), "visitor"));
        String office = relations.appointments.get(viewer.name());
        lines.add(office == null ? "No office." : "Office: " + office + " (a title; it grants no server powers)");
        return lines;
    }

    private static List<String> contracts(KingdomState state, PlayerRelations relations, Viewer viewer) {
        List<String> lines = new ArrayList<>();
        if (state.contracts == null) return List.of("None.");
        for (Contract contract : state.contracts.open(viewer.day())) {
            String progress = !contract.type().tracked() ? ""
                : relations.contracts.engaged(contract.id(), viewer.uuid())
                ? " [yours: " + relations.contracts.of(contract.id(), viewer.uuid()) + "/" + contract.required() + "]" : " [not accepted]";
            lines.add(contract + progress);
        }
        return lines.isEmpty() ? List.of("None.") : lines;
    }

    private static List<String> diplomacy(String id, KingdomState state, PlayerRelations relations, ForeignAffairs foreign, Viewer viewer) {
        List<String> lines = new ArrayList<>();
        Agreements.Agreement agreement = relations.agreements.active(viewer.uuid());
        lines.add(agreement == null ? "No agreement with you." : "Your agreement: " + agreement);
        if (foreign.sanctionsPlayer(viewer.name(), viewer.uuid())) lines.add("This kingdom sanctions you: no trade, contracts or petitions.");
        for (Treaty treaty : state.civic().treaties.active()) {
            TreatyTerms terms = foreign.terms.get(treaty.key());
            lines.add("Treaty " + treaty.key() + " with " + treaty.other(id) + (terms == null ? "" : " (" + terms.type() + ")")
                + (treaty.expiresDay == null ? "" : " until day " + treaty.expiresDay));
        }
        if (state.military != null && !state.military.wars.isEmpty()) lines.add("At war with: " + state.military.wars.keySet());
        return lines;
    }

    private static Section section(String title, List<String> lines) {
        List<String> bounded = new ArrayList<>();
        for (String line : lines.subList(Math.max(0, lines.size() - MAX_LINES_PER_SECTION), lines.size()))
            bounded.add(line.length() > MAX_LINE ? line.substring(0, MAX_LINE) : line);
        return new Section(title, bounded.isEmpty() ? List.of("None.") : bounded);
    }

    private static String or(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    /** JSON for the payload; sections are dropped from the end until it fits. */
    public String toJson() {
        List<Section> kept = new ArrayList<>(sections);
        String json = GSON.toJson(new PlayerView(kingdom, title, kept));
        while (json.length() > MAX_JSON && kept.size() > 1) {
            kept.removeLast();
            json = GSON.toJson(new PlayerView(kingdom, title, kept));
        }
        return json;
    }

    public static PlayerView fromJson(String json) {
        return GSON.fromJson(json, PlayerView.class);
    }

    public String toText() {
        StringBuilder text = new StringBuilder(title + " (" + kingdom + ")");
        for (Section section : sections) {
            text.append("\n== ").append(section.title()).append(" ==");
            for (String line : section.lines()) text.append("\n").append(line);
        }
        return text.toString();
    }
}
