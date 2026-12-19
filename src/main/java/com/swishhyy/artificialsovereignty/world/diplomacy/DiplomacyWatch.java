package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyTerms;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyWatch;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.players.KingdomHost;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The server's side of typed treaties and contact between Kings: daily term checks, attacks between
 * treaty partners, defence-pact alerts, physical meetings of Kings and who has heard of whom.
 */
public final class DiplomacyWatch {
    public static final int MEETING_CHECK_TICKS = 100;
    /** Kings must stand this close to meet, the same reach as messenger delivery. */
    public static final double MEETING_DISTANCE_SQR = 16;
    private static final int INBOX_LIMIT = 32;
    private static final int NOTICE_CHARACTERS = 400;
    private static final int MAX_RELATIONSHIPS = 128;
    private final KingdomHost host;
    /** "a|b|day" pairs already met or alerted today; transient, so a restart can at most repeat one notice. */
    private final Set<String> today = new HashSet<>();
    private long todayDay = -1;

    public DiplomacyWatch(KingdomHost host) {
        this.host = host;
    }

    public void tick(MinecraftServer server) {
        long day = host.day(server);
        if (day != todayDay) {
            today.clear();
            todayDay = day;
        }
        for (String id : host.kingdoms().keySet()) {
            KingdomState state = host.standing(id);
            if (state == null) continue;
            heardFrom(state, day);
            ForeignAffairs foreign = state.relations().foreign();
            if (foreign.checkedDay != day) {
                foreign.checkedDay = day;
                daily(server, id, state, day);
            }
        }
        if (server.getTickCount() % MEETING_CHECK_TICKS == 0) meetings(server, day);
    }

    /** A citizen of {@code attacker} hurt a citizen of {@code victim}. */
    public void attack(MinecraftServer server, String victim, String attacker, BlockPos where) {
        if (victim.equals(attacker)) return;
        long day = host.day(server);
        KingdomState victimState = host.standing(victim), attackerState = host.standing(attacker);
        if (victimState == null || attackerState == null) return;
        recordIncident(server, victim, victimState, attacker, attackerState, where, day);
        for (Treaty treaty : victimState.civic().treaties.active()) {
            if (!treaty.other(victim).equals(attacker)) continue;
            KingdomState proposer = host.kingdoms().get(treaty.proposer);
            TreatyTerms terms = proposer.relations().foreign().terms.get(treaty.key());
            if (terms == null) continue;
            TreatyWatch.Finding finding = TreatyWatch.attack(treaty, terms, proposer.relations().foreign(), attacker, day,
                "near " + where.getX() + "," + where.getZ());
            if (finding != null) apply(server, finding, day);
        }
        alertAllies(server, victim, victimState, attacker, where, day);
    }

    /** Both Kings keep a dated record of the first attack between their people each day; nothing is inferred from it. */
    private void recordIncident(MinecraftServer server, String victim, KingdomState victimState, String attacker, KingdomState attackerState,
                                BlockPos where, long day) {
        if (!today.add(attacker + "|" + victim + "|incident")) return;
        String place = " near " + where.getX() + "," + where.getZ();
        victimState.relations().foreign().incident(day, "citizens of " + attacker + " attacked ours" + place);
        attackerState.relations().foreign().incident(day, "our citizens attacked citizens of " + victim + place);
        victimState.relations().foreign().contact(attacker, day);
        host.event(server, victim, "foreign_attack", "Citizens of " + attacker + " attacked our people" + place);
        host.nudge(server, victimState);
    }

    /** Defence, alliance and vassalage partners hear of an attack if word can reach them. */
    private void alertAllies(MinecraftServer server, String victim, KingdomState victimState, String attacker, BlockPos where, long day) {
        for (Treaty treaty : victimState.civic().treaties.active()) {
            String ally = treaty.other(victim);
            KingdomState allyState = host.standing(ally);
            KingdomState proposer = host.kingdoms().get(treaty.proposer);
            TreatyTerms terms = proposer == null ? null : proposer.relations().foreign().terms.get(treaty.key());
            if (allyState == null || ally.equals(attacker) || terms == null || !terms.mutualDefense()) continue;
            boolean reachable = !"messenger".equals(host.configuration().world().communication()) || Embassies.present(server, allyState, victimState);
            if (!reachable || !today.add(ally + "|" + victim + "|alert")) continue;
            notify(server, ally, victim + ": our citizens were attacked by " + attacker + " near " + where.getX() + "," + where.getZ()
                + " (" + terms.type() + " treaty " + treaty.key() + ")");
            allyState.relations().foreign().contact(attacker, day);
        }
    }

    private void daily(MinecraftServer server, String id, KingdomState state, long day) {
        List<TreatyWatch.Finding> findings = TreatyWatch.daily(id, state.civic().treaties, state.relations().foreign(), day,
            king -> {
                KingdomState kingdom = host.kingdoms().get(king);
                return kingdom == null ? 0 : kingdom.government.radius;
            },
            (a, b) -> {
                KingdomState kingdom = host.kingdoms().get(a);
                return kingdom != null && kingdom.military != null && kingdom.military.wars.containsKey(b);
            });
        for (TreatyWatch.Finding finding : findings) apply(server, finding, day);
    }

    private void apply(MinecraftServer server, TreatyWatch.Finding finding, long day) {
        String proposerId = finding.treatyKey().substring(0, finding.treatyKey().indexOf(':'));
        KingdomState proposer = host.kingdoms().get(proposerId);
        Treaty treaty = proposer.civic().treaties.get(finding.treatyKey());
        if (treaty == null) return;
        String partnerId = treaty.partner;
        KingdomState partner = host.kingdoms().get(partnerId);
        for (String party : List.of(proposerId, partnerId)) {
            KingdomState state = host.kingdoms().get(party);
            if (state == null) continue;
            if (finding.event() != TreatyWatch.Event.ULTIMATUM) state.relations().foreign().violation(day, finding.text());
            notify(server, party, "[treaty " + finding.treatyKey() + "] " + finding.text());
        }
        if (finding.ends() && treaty.status == Treaty.Status.ACTIVE) {
            treaty.breakBy(finding.culprit(), day);
            mirror(proposer, partner, treaty, day, "treaty " + treaty.key() + " ended: broken by " + finding.culprit() + " (" + finding.text() + ")");
        }
        if (finding.event() == TreatyWatch.Event.ULTIMATUM) {
            treaty.status = Treaty.Status.EXPIRED;
            treaty.changedDay = day;
            mirror(proposer, partner, treaty, day, "ultimatum " + treaty.key() + " expired unanswered");
            if (finding.war()) declareWar(server, proposerId, proposer, partnerId, day);
        }
    }

    /** Copies the proposer's treaty to the partner's book, notes it in both histories and drops typed terms if it ended. */
    private static void mirror(KingdomState proposer, KingdomState partner, Treaty treaty, long day, String note) {
        TreatyBook own = proposer.civic().treaties;
        own.note(day, note);
        if (partner != null) {
            partner.civic().treaties.mirror(treaty);
            partner.civic().treaties.note(day, note);
            partner.relations().foreign().forget(treaty.key());
        }
        proposer.relations().foreign().forget(treaty.key());
    }

    /** An ultimatum's consequence, only where the server allows war between Kings at the moment it falls due. */
    private void declareWar(MinecraftServer server, String self, KingdomState state, String target, long day) {
        if (!host.configuration().rules().allowKingWarfare() || host.standing(target) == null) {
            host.event(server, self, "war", "The ultimatum to " + target + " expired; war is not allowed on this server, so nothing follows.");
            return;
        }
        String subject = "king:" + target;
        if (state.government.relationships.size() < MAX_RELATIONSHIPS || state.government.relationships.containsKey(subject))
            state.government.setRelationship(subject, "hostile");
        if (state.military().wars.putIfAbsent(target, day) == null) {
            String text = self + " formally declares war on " + target + " as its ultimatum warned (day " + day + ")";
            notify(server, target, text);
            host.event(server, self, "war", text);
        }
    }

    private void meetings(MinecraftServer server, long day) {
        List<String> ids = host.kingdoms().keySet().stream().filter(id -> host.standing(id) != null).sorted().toList();
        for (int i = 0; i < ids.size(); i++) {
            KingdomState first = host.kingdoms().get(ids.get(i));
            Villager firstKing = host.king(server, first);
            if (firstKing == null) continue;
            for (int j = i + 1; j < ids.size(); j++) {
                KingdomState second = host.kingdoms().get(ids.get(j));
                Villager secondKing = host.king(server, second);
                if (secondKing == null || secondKing.level() != firstKing.level() || firstKing.distanceToSqr(secondKing) > MEETING_DISTANCE_SQR
                    || !today.add(ids.get(i) + "|" + ids.get(j) + "|meeting")) continue;
                BlockPos at = firstKing.blockPosition();
                meet(server, ids.get(i), first, ids.get(j), at, day);
                meet(server, ids.get(j), second, ids.get(i), at, day);
            }
        }
    }

    private void meet(MinecraftServer server, String self, KingdomState state, String other, BlockPos at, long day) {
        ForeignAffairs foreign = state.relations().foreign();
        foreign.contact(other, day);
        foreign.meeting(day, "met King " + other + " at " + at.getX() + "," + at.getZ());
        host.event(server, self, "meeting", "Met King " + other + " in person at " + at.getX() + "," + at.getZ()
            + "; treaties and declarations can be exchanged now");
        host.nudge(server, state);
    }

    /** Correspondence names its sender, so the recipient now knows that kingdom exists. */
    private void heardFrom(KingdomState state, long day) {
        for (String line : state.inbox) {
            int colon = line.indexOf(':');
            if (colon > 0 && host.kingdoms().containsKey(line.substring(0, colon))) state.relations().foreign().contact(line.substring(0, colon), day);
        }
    }

    private void notify(MinecraftServer server, String kingId, String text) {
        KingdomState state = host.kingdoms().get(kingId);
        if (state == null) return;
        String notice = text.length() > NOTICE_CHARACTERS ? text.substring(0, NOTICE_CHARACTERS) : text;
        if (state.inbox.size() < INBOX_LIMIT) state.inbox.add("treaty watch: " + notice);
        host.event(server, kingId, "treaty_watch", notice);
        host.nudge(server, state);
    }
}
