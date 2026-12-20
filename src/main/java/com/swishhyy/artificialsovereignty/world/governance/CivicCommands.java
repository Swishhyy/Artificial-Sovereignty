package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.Appointments;
import com.swishhyy.artificialsovereignty.governance.CivicRecords;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.ArrayList;
import java.util.List;

/**
 * Player chat commands addressed to a King ("@king ...") for citizenship, payments, offices, custody and
 * officer powers. Every action is in person and bounded; officer powers never exceed what the King's polity grants.
 */
final class CivicCommands {
    /** An officer arrests in person: the target must be this close. */
    private static final double ARREST_DISTANCE_SQR = 64;
    private static final int MAX_INBOX = 32;
    /** Same membership cap as the existing join flow. */
    private static final int MAX_MEMBERS = 128;
    private static final int MAX_ENVOY_TEXT = 300;
    private final CivicWorld world;
    private final Payments payments;
    private final Custody custody;

    CivicCommands(CivicWorld world, Payments payments, Custody custody) {
        this.world = world;
        this.payments = payments;
        this.custody = custody;
    }

    /** True when the text was a civic command and has been answered. */
    boolean handle(ServerPlayer player, String id, KingdomState state, String text) {
        MinecraftServer server = player.level().getServer();
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        String reply;
        if (lower.equals("apply") || lower.startsWith("apply ")) reply = apply(server, id, state, player);
        else if (lower.equals("join")) {
            reply = join(server, id, state, player);
            if (reply == null) return false; // eligible: the existing join flow admits the player
        } else if (lower.equals("pay tax")) reply = payments.payTax(server, id, state, player);
        else if (lower.equals("pay restitution")) reply = payments.payRestitution(server, id, state, player);
        else if (lower.equals("claim bounty")) reply = payments.claimBounties(server, id, state, player);
        else if (lower.startsWith("accept office ")) reply = acceptOffice(server, id, state, player, text.substring(14).trim());
        else if (lower.startsWith("resign office ")) reply = resign(server, id, state, player, text.substring(14).trim());
        else if (lower.equals("surrender")) reply = custody.surrender(server, id, state, player);
        else if (lower.startsWith("arrest ")) reply = arrest(server, id, state, player, text.substring(7).trim());
        else if (lower.startsWith("envoy ")) reply = envoy(server, id, state, player, text.substring(6).trim());
        else if (lower.startsWith("rally ")) reply = rally(id, state, player, text.substring(6).trim());
        else if (lower.equals("standing")) reply = standing(server, id, state, player);
        else if (lower.equals("government")) reply = government(state);
        else return false;
        player.sendSystemMessage(Component.literal(reply));
        return true;
    }

    /** Null when the player may join through the existing flow (after any fee); otherwise the refusal. */
    private String join(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String name = player.getName().getString();
        if (!world.config().rules().allowPlayerJoining() || world.config().world().membershipMode().equals("deny")
            || "member".equals(state.members.get(name))) return null; // the existing flow answers these
        // Checked before any fee is taken: the King's refusal stands until the King itself changes it.
        if ("denied".equals(state.members.get(name))) return id + " has refused your membership.";
        String refusal = refusal(server, state, player);
        if (refusal != null) return refusal;
        boolean open = world.config().world().membershipMode().equals("allow");
        if (!open && !"invited".equals(state.members.get(name))) return apply(server, id, state, player);
        if (state.members.size() >= MAX_MEMBERS && !state.members.containsKey(name)) return "The kingdom has no room for more members.";
        Polity.MembershipRules rules = state.government.polity().membershipRules;
        if (rules != null && !payments.payFee(server, id, state, player, rules.feeItem(), rules.feeCount()))
            return "Joining " + id + " costs " + rules.feeCount() + " " + rules.feeItem() + ", paid in person near the King.";
        state.civic().citizenship.bind(player.getUUID().toString(), name);
        state.civic().citizenship.withdraw(player.getUUID().toString());
        return null;
    }

    private String apply(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String name = player.getName().getString();
        if (!world.config().rules().allowPlayerJoining() || world.config().world().membershipMode().equals("deny"))
            return "Player membership is disabled.";
        if ("member".equals(state.members.get(name))) return "You are already a member of " + id + ".";
        String refusal = refusal(server, state, player);
        if (refusal != null) return refusal;
        // A repeated application changes nothing, so it writes no event, save or early review.
        if (state.civic().citizenship.application(player.getUUID().toString()) != null)
            return "Your application to " + id + " is already recorded; the King will answer.";
        if (!state.civic().citizenship.apply(player.getUUID().toString(), name, CivicWorld.day(server)))
            return "The King's list of applications is full; try again later.";
        Payments.note(server, state, player, "applied", "");
        world.event(server, id, "membership_application", name + " applied for membership");
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        world.save();
        return "Your application to " + id + " is recorded; the King will answer.";
    }

    /** The King's declared membership rules, checked against this kingdom's own records. */
    private static String refusal(MinecraftServer server, KingdomState state, ServerPlayer player) {
        String uuid = player.getUUID().toString();
        long day = CivicWorld.day(server);
        Justice justice = state.civic().justice;
        if (justice.exiled(uuid, day)) return "You are exiled and may not join.";
        Polity.MembershipRules rules = state.government.polity().membershipRules;
        if (rules == null) return null;
        if (rules.refuseWanted() && justice.wanted(uuid, day)) return "The kingdom does not admit wanted players.";
        var record = justice.get(uuid);
        if (rules.maxOffenses() > 0 && record != null && record.total > rules.maxOffenses())
            return "Your criminal record exceeds the " + rules.maxOffenses() + " offenses the kingdom admits.";
        return null;
    }

    private String acceptOffice(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String office) {
        Appointments.Holder holder = state.civic().appointments.accept(office, player.getUUID().toString(), player.getName().getString());
        if (holder == null) return "You have no offer for office " + office + ". Your offers: " + state.civic().appointments.offersFor(player.getUUID().toString());
        Payments.note(server, state, player, "appointed", office);
        world.event(server, id, "appointment", player.getName().getString() + " accepted the office " + office);
        world.save();
        return "You now hold the office " + office + " of " + com.swishhyy.artificialsovereignty.players.CitizenSpeech.kingdomName(id, state) + ". Powers: "
            + state.government.polity().authority.getOrDefault(office, List.of());
    }

    private String resign(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String office) {
        Appointments.Holder holder = state.civic().appointments.holder(office);
        if (holder == null || !holder.uuid().equals(player.getUUID().toString())) return "You do not hold office " + office + ".";
        state.civic().appointments.vacate(office);
        world.event(server, id, "appointment", player.getName().getString() + " resigned the office " + office);
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        world.save();
        return "You resigned the office " + office + ".";
    }

    private static boolean holdsPower(KingdomState state, ServerPlayer player, String power) {
        Polity polity = state.government.polity();
        return state.civic().appointments.officesOf(player.getUUID().toString()).stream().anyMatch(office -> polity.holdsPower(office, power));
    }

    private String arrest(MinecraftServer server, String id, KingdomState state, ServerPlayer officer, String targetName) {
        if (!holdsPower(state, officer, "arrest")) return "You hold no office of " + id + " with the arrest power.";
        ServerPlayer target = server.getPlayerList().getPlayerByName(targetName);
        if (target == null || target == officer || target.level() != officer.level() || target.distanceToSqr(officer) > ARREST_DISTANCE_SQR
            || !world.inClaim(state, target.level(), target.blockPosition()))
            return "Stand within 8 blocks of " + targetName + " inside the territory to arrest them.";
        return custody.arrest(server, id, state, target, "officer " + officer.getName().getString());
    }

    /** A diplomat carries a message to another King: in person when the server uses messengers. */
    private String envoy(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String text) {
        if (!holdsPower(state, player, "diplomacy")) return "You hold no office of " + id + " with the diplomacy power.";
        int space = text.indexOf(' ');
        if (space <= 0) return "Use: @" + id + " envoy <king id> <message>";
        String destination = text.substring(0, space);
        String message = text.substring(space + 1).trim();
        KingdomState target = world.kingdoms().get(destination);
        if (target == null || target.collapsed || destination.equals(id) || message.isEmpty()) return "No such King to address.";
        if (world.config().world().communication().equals("messenger")) {
            Citizen recipient = world.king(server, target);
            if (!Payments.nearKing(player, recipient, Payments.NEAR_KING_DISTANCE_SQR)) return "Deliver the message in person: approach King " + destination + ".";
        }
        if (target.inbox.size() >= MAX_INBOX) return "King " + destination + " has too much unread correspondence.";
        String bounded = message.length() > MAX_ENVOY_TEXT ? message.substring(0, MAX_ENVOY_TEXT) : message;
        target.inbox.add(id + " (by envoy " + player.getName().getString() + "): " + bounded);
        target.nextReviewTick = Math.min(target.nextReviewTick, server.getTickCount() + 20);
        world.event(server, destination, "diplomacy", id + " sent by envoy " + player.getName().getString() + ": " + bounded);
        world.event(server, id, "diplomacy", "Envoy " + player.getName().getString() + " told " + destination + ": " + bounded);
        return "Delivered to " + destination + ".";
    }

    /** A commander moves a squad's rally point to where they stand, inside the claim in the home dimension. */
    private String rally(String id, KingdomState state, ServerPlayer player, String squadName) {
        if (!holdsPower(state, player, "command")) return "You hold no office of " + id + " with the command power.";
        Squad squad = state.military().squads.get(squadName);
        if (squad == null) return "No squad " + squadName + ". Squads: " + state.military().squads.keySet();
        String dimension = player.level().dimension().identifier().toString();
        if (!dimension.equals(state.kingDimension) || !world.inClaim(state, player.level(), player.blockPosition()))
            return "Stand inside the territory, in its home dimension, to set a rally point.";
        state.military().squads.put(squadName, new Squad(squad.members(), squad.leader(),
            new Squad.Rally(player.getBlockX(), player.getBlockY(), player.getBlockZ(), dimension)));
        world.event(player.level().getServer(), id, "military", "Commander " + player.getName().getString() + " set squad "
            + squadName + "'s rally point to " + player.blockPosition().toShortString());
        world.save();
        return "Squad " + squadName + " will rally at " + player.blockPosition().toShortString() + ".";
    }

    private static String standing(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String uuid = player.getUUID().toString();
        String name = player.getName().getString();
        long day = CivicWorld.day(server);
        CivicRecords civic = state.civic();
        Justice justice = civic.justice;
        List<String> lines = new ArrayList<>();
        lines.add(id + ": membership " + state.members.getOrDefault(name, "visitor") + ", stance " + state.government.playerStance(name, uuid));
        if (civic.citizenship.application(uuid) != null) lines.add("application pending since day " + civic.citizenship.application(uuid).day());
        var record = justice.get(uuid);
        if (record != null) {
            lines.add("offenses " + record.total);
            if (justice.wanted(uuid, day)) lines.add("wanted until day " + record.wantedUntilDay);
            if (record.fineOwed > 0) lines.add("fine owed " + record.fineOwed + " bread");
            if (!justice.restitutionOwed(uuid).isEmpty()) lines.add("restitution owed " + justice.restitutionOwed(uuid));
            if (justice.exiled(uuid, day)) lines.add("exiled until day " + record.exiledUntilDay);
            if (justice.arrested(uuid)) lines.add("under arrest");
            if (justice.detained(uuid, day)) lines.add("detained until day " + record.detainedUntilDay);
        }
        if (civic.trials.pending(uuid)) lines.add("awaiting trial");
        if (civic.taxes.arrears(name) > 0) lines.add("tax arrears " + civic.taxes.arrears(name) + " days");
        List<String> offices = civic.appointments.officesOf(uuid);
        if (!offices.isEmpty()) lines.add("offices " + offices);
        List<String> offers = civic.appointments.offersFor(uuid);
        if (!offers.isEmpty()) lines.add("offered offices " + offers + " (accept office <office>)");
        if (!civic.bounties.earnedBy(uuid).isEmpty()) lines.add("bounty reward due (claim bounty)");
        return String.join("; ", lines);
    }

    private static String government(KingdomState state) {
        String polity = state.government.polity().describe();
        String records = state.government.lawRecords == null || state.government.lawRecords.isEmpty() ? "" : "\nLaw records: " + state.government.lawRecords;
        return state.government.name + (polity.isEmpty() ? "" : "\n" + polity) + "\nOffices: " + state.government.offices
            + "\nHolders: " + state.civic().appointments.summary() + records;
    }
}
