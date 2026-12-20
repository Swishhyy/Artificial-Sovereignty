package com.swishhyy.artificialsovereignty.diplomacy;

import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

/**
 * Deterministic checks of typed treaty terms. The proposer's records are authoritative, so the
 * daily check runs over treaties the kingdom proposed; the world side applies the findings to both
 * parties. Terms of a treaty that is not (yet) active bind nobody, except an ultimatum's deadline.
 */
public final class TreatyWatch {
    public enum Event { VIOLATION, TRIBUTE_MISSED, ULTIMATUM }

    /**
     * Something the parties must hear about. {@code ends} means the treaty's endsIf clause makes it
     * end now, broken by {@code culprit}; {@code war} is an ultimatum whose consequence is war.
     */
    public record Finding(String treatyKey, Event event, String culprit, String text, boolean ends, boolean war) {}

    private TreatyWatch() {}

    /**
     * Runs once per day for kingdom {@code self}. {@code radius} gives a King's current claim radius,
     * {@code atWar} whether the first King has declared war on the second.
     */
    public static List<Finding> daily(String self, TreatyBook book, ForeignAffairs foreign, long day,
                                      ToIntFunction<String> radius, BiPredicate<String, String> atWar) {
        List<Finding> findings = new ArrayList<>();
        for (var entry : List.copyOf(foreign.terms.entrySet())) {
            String key = entry.getKey();
            TreatyTerms terms = entry.getValue();
            Treaty treaty = book.get(key);
            if (treaty == null || !treaty.live()) {
                foreign.forget(key);
                continue;
            }
            if (!treaty.proposer.equals(self)) continue;
            if (treaty.status == Treaty.Status.PROPOSED) {
                if ("ultimatum".equals(terms.type()) && day >= terms.deadlineDay())
                    findings.add(new Finding(key, Event.ULTIMATUM, treaty.partner, treaty.partner + " let the ultimatum " + key
                        + " pass its deadline unanswered", false, "war".equals(terms.onExpiry())));
                continue;
            }
            obligations(key, treaty, terms, foreign, day, findings);
            wars(key, treaty, terms, foreign, atWar, findings);
            territory(key, treaty, terms, foreign, radius, findings);
        }
        return findings;
    }

    /** An attack by a citizen of {@code attacker} on its treaty partner's citizen; reported once per treaty, party and day. */
    public static Finding attack(Treaty treaty, TreatyTerms terms, ForeignAffairs proposerAffairs, String attacker, long day, String where) {
        if (treaty.status != Treaty.Status.ACTIVE || !terms.pacific()) return null;
        if (!proposerAffairs.noteOnce(treaty.key() + "|attack|" + attacker + "|" + day)) return null;
        return new Finding(treaty.key(), Event.VIOLATION, attacker, attacker + "'s citizens attacked " + treaty.other(attacker)
            + "'s citizens " + where + " despite " + terms.type() + " treaty " + treaty.key(), terms.endsOn("violation"), false);
    }

    private static void obligations(String key, Treaty treaty, TreatyTerms terms, ForeignAffairs foreign, long day, List<Finding> findings) {
        for (TreatyTerms.Obligation obligation : terms.obligations(treaty.proposer, treaty.partner)) {
            TributeLedger ledger = foreign.ledger(key, obligation.payer());
            int missed = ledger.settle(TributeLedger.period(treaty.changedDay, day, terms.everyDays()));
            if (missed > 0)
                findings.add(new Finding(key, Event.TRIBUTE_MISSED, obligation.payer(), obligation.payer() + " missed " + missed
                    + " payment(s) of " + obligation.items() + " owed to " + obligation.recipient() + " under " + key + " (" + ledger + ")",
                    terms.endsOn("tribute_missed"), false));
        }
    }

    private static void wars(String key, Treaty treaty, TreatyTerms terms, ForeignAffairs foreign,
                             BiPredicate<String, String> atWar, List<Finding> findings) {
        for (String party : List.of(treaty.proposer, treaty.partner)) {
            String other = treaty.other(party);
            if (!atWar.test(party, other)) continue;
            boolean ends = terms.endsOn("war") || terms.pacific() && terms.endsOn("violation");
            if ((terms.pacific() || ends) && foreign.noteOnce(key + "|war|" + party))
                findings.add(new Finding(key, Event.VIOLATION, party, party + " is at war with " + other
                    + (terms.pacific() ? " despite " + terms.type() + " treaty " : " under treaty ") + key, ends, false));
        }
    }

    private static void territory(String key, Treaty treaty, TreatyTerms terms, ForeignAffairs foreign,
                                  ToIntFunction<String> radius, List<Finding> findings) {
        if (terms.maxRadius() == null) return;
        for (Map.Entry<String, Integer> cap : terms.maxRadius().entrySet()) {
            int actual = radius.applyAsInt(cap.getKey());
            if (actual > cap.getValue() && foreign.noteOnce(key + "|territory|" + cap.getKey()))
                findings.add(new Finding(key, Event.VIOLATION, cap.getKey(), cap.getKey() + " claims radius " + actual
                    + " beyond the " + cap.getValue() + " agreed in " + key, terms.endsOn("violation"), false));
        }
    }
}
