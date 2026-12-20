package com.swishhyy.artificialsovereignty.world.governance;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.Appointments;
import com.swishhyy.artificialsovereignty.governance.Bounties;
import com.swishhyy.artificialsovereignty.governance.CivicOrders;
import com.swishhyy.artificialsovereignty.governance.CivicRecords;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Resolves and checks every civics order against the kingdom's records, then applies them together. */
public final class CivicsHandler implements DecisionHandler {
    private static final String CITIZEN = "citizen:";
    private static final String PLAYER = "player:";
    /** Same membership cap as the join command. */
    private static final int MAX_MEMBERS = 128;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        CivicOrders orders = CivicOrders.parse(value);
        KingdomState kingdom = context.kingdom();
        CivicRecords civic = kingdom.civic();
        Set<String> citizens = new HashSet<>();
        kingdom.workers.forEach(worker -> citizens.add(worker.uuid));
        long day = context.day();
        List<Runnable> steps = new ArrayList<>();

        for (var entry : orders.verdicts().entrySet()) {
            CivicOrders.Verdict verdict = entry.getValue();
            if (entry.getKey().startsWith(CITIZEN)) {
                String uuid = citizen(entry.getKey(), citizens);
                if (verdict.fineBread() > 0 || verdict.exileDays() > 0 || verdict.restitutionItem() != null)
                    throw new IllegalArgumentException("A citizen's sentence can only be detainDays");
                if (verdict.detainDays() > 0 && !CivicAuthority.active().settings().responseEnabled("detain"))
                    throw new IllegalArgumentException("This server does not allow detention");
                steps.add(() -> judgeCitizen(context, uuid, verdict, day));
            } else {
                String uuid = player(civic, entry.getKey());
                if (!civic.trials.pending(uuid)) throw new IllegalArgumentException("No pending trial for " + entry.getKey());
                requireAllowed(verdict);
                steps.add(() -> judgePlayer(context, uuid, verdict, day));
            }
        }

        Map<String, String> bountyTargets = new LinkedHashMap<>();
        for (var entry : orders.bounties().entrySet()) {
            String uuid = player(civic, entry.getKey());
            if (entry.getValue() != null) {
                if (!CivicAuthority.active().settings().allowBounties() || !context.config().rules().allowPlayerHostility())
                    throw new IllegalArgumentException("This server does not allow bounties");
                if (civic.justice.get(uuid) == null) throw new IllegalArgumentException("Bounties need a criminal record; " + entry.getKey() + " has none");
            }
            bountyTargets.put(uuid, entry.getKey());
        }
        bountyTargets.forEach((uuid, subject) -> {
            CivicOrders.BountyOrder order = orders.bounties().get(subject);
            steps.add(() -> {
                if (order == null) civic.bounties.cancel(uuid);
                else civic.bounties.post(uuid, civic.playerName(uuid), order.item(), order.count(), day, order.days());
                context.events().append(context.kingId(), "bounty", order == null ? "Withdrew the bounty on " + civic.playerName(uuid)
                    : "Posted a bounty of " + order.count() + " " + order.item() + " on " + civic.playerName(uuid));
            });
        });
        Set<String> afterBounties = new HashSet<>(civic.bounties.targets());
        bountyTargets.forEach((uuid, subject) -> {
            if (orders.bounties().get(subject) == null) afterBounties.remove(uuid);
            else afterBounties.add(uuid);
        });
        if (afterBounties.size() > Bounties.MAX_BOUNTIES) throw new IllegalArgumentException("At most " + Bounties.MAX_BOUNTIES + " bounties; withdraw some first");

        Set<String> offices = offices(context, kingdom);
        for (var entry : orders.appointments().entrySet()) {
            String office = entry.getKey();
            if (!offices.contains(office)) throw new IllegalArgumentException("No office " + office + "; create it in government.offices");
            String holder = entry.getValue();
            if (holder.isEmpty()) {
                steps.add(() -> {
                    Appointments.Holder vacated = civic.appointments.vacate(office);
                    if (vacated != null) context.events().append(context.kingId(), "appointment", vacated.name() + " left the office " + office);
                });
            } else if (holder.startsWith(CITIZEN)) {
                String uuid = citizen(holder, citizens);
                steps.add(() -> {
                    civic.appointments.appoint(office, new Appointments.Holder(CITIZEN + uuid, uuid, day));
                    context.events().append(context.kingId(), "appointment", "Citizen " + uuid + " appointed " + office);
                });
            } else {
                String[] known = offeredPlayer(context, civic, holder.substring(PLAYER.length()));
                steps.add(() -> offer(context, civic, office, known[0], known[1], day));
            }
        }

        var draftPolitics = new com.swishhyy.artificialsovereignty.governance.Politics();
        draftPolitics.factions.putAll(civic.politics.factions);
        orders.dissolved().forEach(draftPolitics.factions::remove);
        orders.factions().forEach((name, faction) -> draftPolitics.setFaction(name, faction, citizens));
        if (!orders.factions().isEmpty() || !orders.dissolved().isEmpty())
            steps.add(() -> {
                civic.politics.factions.clear();
                civic.politics.factions.putAll(draftPolitics.factions);
                context.events().append(context.kingId(), "factions", "Factions now " + civic.politics.factions.keySet());
            });

        if (orders.clearPrison()) steps.add(() -> kingdom.government.polity().prison = null);
        if (orders.prison() != null) {
            Polity.Prison prison = prison(context, kingdom, orders.prison());
            steps.add(() -> {
                kingdom.government.polity().prison = prison;
                context.events().append(context.kingId(), "prison", "Prison set at " + prison.x() + "," + prison.y() + "," + prison.z()
                    + " radius " + prison.radius());
            });
        }

        for (var entry : orders.applications().entrySet()) {
            String uuid = civic.citizenship.applicant(entry.getKey());
            if (uuid == null) throw new IllegalArgumentException("No pending application from " + entry.getKey());
            boolean accept = entry.getValue();
            steps.add(() -> answer(context, kingdom, uuid, accept));
        }
        return () -> steps.forEach(Runnable::run);
    }

    /** Sentences use the same server switches as law responses. */
    private static void requireAllowed(CivicOrders.Verdict verdict) {
        var settings = CivicAuthority.active().settings();
        if (verdict.detainDays() > 0 && (!settings.responseEnabled("detain") || settings.playerDetention().equals("off")))
            throw new IllegalArgumentException("This server does not allow detaining players");
        if (verdict.fineBread() > 0 && !settings.responseEnabled("fine")) throw new IllegalArgumentException("This server does not allow fines");
        if (verdict.exileDays() > 0 && !settings.responseEnabled("exile")) throw new IllegalArgumentException("This server does not allow exile");
        if (verdict.restitutionItem() != null && !settings.responseEnabled("restitution"))
            throw new IllegalArgumentException("This server does not allow restitution");
    }

    private static void judgePlayer(DecisionContext context, String uuid, CivicOrders.Verdict verdict, long day) {
        CivicRecords civic = context.kingdom().civic();
        String name = civic.playerName(uuid);
        civic.trials.close(uuid);
        civic.justice.open(uuid, name, day);
        List<String> sentence = new ArrayList<>();
        if (!verdict.guilty()) civic.justice.release(uuid);
        else {
            if (verdict.detainDays() > 0) {
                civic.justice.detain(uuid, day + verdict.detainDays());
                sentence.add("detention until day " + (day + verdict.detainDays()));
            } else civic.justice.release(uuid);
            if (verdict.fineBread() > 0) {
                civic.justice.demandFine(uuid, verdict.fineBread(), day);
                sentence.add("fine " + verdict.fineBread() + " bread");
            }
            if (verdict.exileDays() > 0) {
                civic.justice.exile(uuid, day + verdict.exileDays());
                sentence.add("exile until day " + (day + verdict.exileDays()));
            }
            if (verdict.restitutionItem() != null) {
                String item = verdict.restitutionItem().contains(":") ? verdict.restitutionItem() : "minecraft:" + verdict.restitutionItem();
                civic.justice.demandRestitution(uuid, item, verdict.restitutionCount());
                sentence.add("restitution " + verdict.restitutionCount() + " " + item);
            }
        }
        String summary = verdict.guilty() ? "guilty" + (sentence.isEmpty() ? "" : ": " + String.join(", ", sentence)) : "innocent";
        civic.reputation.record(uuid, name, day, verdict.guilty() ? "convicted" : "acquitted", summary);
        context.events().append(context.kingId(), "trial", name + " found " + summary);
        tell(context, uuid, "The King of " + context.kingId() + " found you " + summary + ".");
    }

    private static void judgeCitizen(DecisionContext context, String uuid, CivicOrders.Verdict verdict, long day) {
        var justice = context.kingdom().civic().justice;
        context.kingdom().civic().trials.close(CITIZEN + uuid);
        if (verdict.guilty() && verdict.detainDays() > 0) justice.detainCitizen(uuid, day + verdict.detainDays());
        else justice.releaseCitizen(uuid);
        context.events().append(context.kingId(), "trial", "Citizen " + uuid + " found " + (verdict.guilty() ? "guilty"
            + (verdict.detainDays() > 0 ? ", detained until day " + (day + verdict.detainDays()) : "") : "innocent"));
    }

    private static void offer(DecisionContext context, CivicRecords civic, String office, String uuid, String name, long day) {
        civic.appointments.offer(office, new Appointments.Holder(PLAYER + uuid, name, day));
        context.events().append(context.kingId(), "appointment", "Offered the office " + office + " to " + name);
        tell(context, uuid, "The King of " + context.kingId() + " offers you the office " + office + ". Say \"@" + context.kingId()
            + " accept office " + office + "\" to accept.");
    }

    private static void answer(DecisionContext context, KingdomState kingdom, String uuid, boolean accept) {
        var application = kingdom.civic().citizenship.withdraw(uuid);
        if (application == null) return;
        var rules = kingdom.government.polity().membershipRules;
        boolean fee = rules != null && rules.feeItem() != null;
        // An accepted applicant who owes a fee is invited and pays it in person when joining.
        String status = !accept ? "denied" : fee ? "invited" : "member";
        if (accept && !kingdom.members.containsKey(application.name()) && kingdom.members.size() >= MAX_MEMBERS) {
            context.events().append(context.kingId(), "membership", "Could not admit " + application.name() + ": membership is full");
            return;
        }
        kingdom.members.put(application.name(), status);
        if (status.equals("member")) kingdom.civic().citizenship.bind(uuid, application.name());
        context.events().append(context.kingId(), "membership", application.name() + "'s application: " + status);
        tell(context, uuid, "Your application to " + context.kingId() + " was " + (accept ? "accepted" + (fee
            ? "; say \"@" + context.kingId() + " join\" near the King and pay the fee of " + rules.feeCount() + " " + rules.feeItem() : "")
            : "denied") + ".");
    }

    /** Offices after this decision's government changes, so a new office can be filled in the same decision. */
    private static Set<String> offices(DecisionContext context, KingdomState kingdom) {
        Set<String> offices = new HashSet<>(kingdom.government.offices.keySet());
        JsonElement government = context.field("government");
        if (government != null && government.isJsonObject() && government.getAsJsonObject().has("offices")
            && government.getAsJsonObject().get("offices").isJsonObject())
            for (var office : government.getAsJsonObject().getAsJsonObject("offices").entrySet()) {
                if (office.getValue().isJsonPrimitive() && office.getValue().getAsString().isBlank()) offices.remove(office.getKey());
                else offices.add(office.getKey());
            }
        return offices;
    }

    private static Polity.Prison prison(DecisionContext context, KingdomState kingdom, CivicOrders.PrisonOrder order) {
        int claim = Math.min(kingdom.government.radius, context.config().world().maxClaimRadius());
        if (!kingdom.claimEstablished || !Government.contains(kingdom.centerX, kingdom.centerZ, order.x(), order.z(), claim - order.radius()))
            throw new IllegalArgumentException("The prison must lie wholly inside your claim (center " + kingdom.centerX + "," + kingdom.centerZ
                + ", radius " + claim + ")");
        return new Polity.Prison(order.x(), order.y(), order.z(), order.radius(), kingdom.kingDimension);
    }

    private static String citizen(String subject, Set<String> citizens) {
        String uuid = subject.substring(CITIZEN.length());
        if (!citizens.contains(uuid)) throw new IllegalArgumentException(subject + " is not one of your citizens");
        return uuid;
    }

    private static String player(CivicRecords civic, String subject) {
        String uuid = civic.resolvePlayer(subject);
        if (uuid == null) throw new IllegalArgumentException("Your kingdom has never observed player " + subject);
        return uuid;
    }

    /** UUID and name of a player the kingdom observed, or who is online now. */
    private static String[] offeredPlayer(DecisionContext context, CivicRecords civic, String subject) {
        String uuid = civic.resolvePlayer(subject);
        if (uuid != null) return new String[] {uuid, civic.playerName(uuid)};
        ServerPlayer online = context.server().getPlayerList().getPlayerByName(subject);
        if (online == null) throw new IllegalArgumentException("Unknown player " + subject + "; they must be online or known to your kingdom");
        return new String[] {online.getUUID().toString(), online.getName().getString()};
    }

    private static void tell(DecisionContext context, String uuid, String text) {
        ServerPlayer player = context.server().getPlayerList().getPlayer(UUID.fromString(uuid));
        if (player != null) player.sendSystemMessage(Component.literal(text));
    }
}
