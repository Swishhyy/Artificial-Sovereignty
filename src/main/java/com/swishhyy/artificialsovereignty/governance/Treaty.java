package com.swishhyy.artificialsovereignty.governance;

/**
 * One treaty as recorded by one kingdom. Each party keeps its own copy, updated by the same
 * transitions. The mod never enforces terms; it only records what the Kings declared.
 */
public final class Treaty {
    public enum Status { PROPOSED, ACTIVE, REJECTED, BROKEN, EXPIRED }
    /** Full terms arrive once as correspondence; summaries repeat only the start. */
    public static final int SUMMARY_TERMS = 160;

    public String id;
    public String proposer;
    public String partner;
    public String terms;
    public Long expiresDay;
    public long proposedDay;
    public long changedDay;
    public Status status = Status.PROPOSED;
    public String brokenBy;

    public static Treaty propose(String id, String proposer, String partner, String terms, Long expiresDay, long day) {
        if (proposer.equals(partner)) throw new IllegalArgumentException("A treaty needs another King");
        if (expiresDay != null && expiresDay <= day) throw new IllegalArgumentException("Treaty " + id + " expiresDay must be after day " + day);
        Treaty treaty = new Treaty();
        treaty.id = id;
        treaty.proposer = proposer;
        treaty.partner = partner;
        treaty.terms = terms;
        treaty.expiresDay = expiresDay;
        treaty.proposedDay = day;
        treaty.changedDay = day;
        return treaty;
    }

    public static String key(String proposer, String id) {
        return proposer + ":" + id;
    }

    public String key() {
        return key(proposer, id);
    }

    public Treaty copy() {
        Treaty copy = new Treaty();
        copy.id = id;
        copy.proposer = proposer;
        copy.partner = partner;
        copy.terms = terms;
        copy.expiresDay = expiresDay;
        copy.proposedDay = proposedDay;
        copy.changedDay = changedDay;
        copy.status = status;
        copy.brokenBy = brokenBy;
        return copy;
    }

    public boolean live() {
        return status == Status.PROPOSED || status == Status.ACTIVE;
    }

    public String other(String king) {
        return king.equals(proposer) ? partner : proposer;
    }

    public void accept(String king, long day) {
        requireReceived(king);
        if (expiresDay != null && expiresDay <= day) throw new IllegalArgumentException("Treaty " + key() + " has already reached its expiry day");
        status = Status.ACTIVE;
        changedDay = day;
    }

    public void reject(String king, long day) {
        requireReceived(king);
        status = Status.REJECTED;
        changedDay = day;
    }

    public void breakBy(String king, long day) {
        if (!king.equals(proposer) && !king.equals(partner)) throw new IllegalArgumentException("Not a party to treaty " + key());
        if (status != Status.ACTIVE) throw new IllegalArgumentException("Treaty " + key() + " is not active");
        status = Status.BROKEN;
        brokenBy = king;
        changedDay = day;
    }

    /** True when this call ended the treaty: unanswered proposals lapse, active treaties pass their expiry day. */
    public boolean expireIfDue(long day, int proposalDays) {
        boolean due = status == Status.PROPOSED && (day - proposedDay > proposalDays || expiresDay != null && day >= expiresDay)
            || status == Status.ACTIVE && expiresDay != null && day > expiresDay;
        if (!due) return false;
        status = Status.EXPIRED;
        changedDay = day;
        return true;
    }

    private void requireReceived(String king) {
        if (status != Status.PROPOSED) throw new IllegalArgumentException("Treaty " + key() + " is not an open proposal");
        if (!king.equals(partner)) throw new IllegalArgumentException("Only " + partner + " can answer treaty " + key());
    }

    @Override public String toString() {
        return key() + " " + proposer + "<->" + partner + " " + status.name().toLowerCase(java.util.Locale.ROOT)
            + " since day " + changedDay + (expiresDay == null ? "" : " expires day " + expiresDay)
            + (brokenBy == null ? "" : " broken by " + brokenBy) + " terms (written by " + proposer + "): \"" + (terms.length() > SUMMARY_TERMS ? terms.substring(0, SUMMARY_TERMS) + "..." : terms) + "\"";
    }
}
