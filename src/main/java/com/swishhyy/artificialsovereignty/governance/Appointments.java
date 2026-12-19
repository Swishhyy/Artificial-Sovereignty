package com.swishhyy.artificialsovereignty.governance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Who holds each office: "citizen:<uuid>" immediately, or "player:<uuid>" once that player accepted
 * the King's offer. An office has one holder; holders gain only the powers the polity attaches to it.
 */
public final class Appointments {
    public record Holder(String subject, String name, long day) {
        public boolean citizen() {
            return subject.startsWith("citizen:");
        }

        public String uuid() {
            return subject.substring(subject.indexOf(':') + 1);
        }
    }

    private Map<String, Holder> holders = new LinkedHashMap<>();
    /** Office to an offered player's holder entry, awaiting "accept office". */
    private Map<String, Holder> offers = new LinkedHashMap<>();

    public void appoint(String office, Holder holder) {
        offers.remove(office);
        holders.put(office, holder);
    }

    public void offer(String office, Holder holder) {
        offers.put(office, holder);
    }

    public Holder accept(String office, String playerUuid, String currentName) {
        Holder offer = offers.get(office);
        if (offer == null || !offer.uuid().equals(playerUuid)) return null;
        offers.remove(office);
        Holder holder = new Holder(offer.subject(), currentName, offer.day());
        holders.put(office, holder);
        return holder;
    }

    public Holder vacate(String office) {
        offers.remove(office);
        return holders.remove(office);
    }

    public Holder holder(String office) {
        return holders.get(office);
    }

    /** Offices currently held by this citizen or player UUID. */
    public java.util.List<String> officesOf(String uuid) {
        return holders.entrySet().stream().filter(entry -> entry.getValue().uuid().equals(uuid)).map(Map.Entry::getKey).toList();
    }

    /** UUIDs of citizens holding any office. */
    public java.util.List<String> citizenHolders() {
        return holders.values().stream().filter(Holder::citizen).map(Holder::uuid).distinct().toList();
    }

    public java.util.List<String> offersFor(String playerUuid) {
        return offers.entrySet().stream().filter(entry -> entry.getValue().uuid().equals(playerUuid)).map(Map.Entry::getKey).toList();
    }

    /** Drops holders and offers for offices that no longer exist. */
    public void retain(java.util.Set<String> offices) {
        holders.keySet().retainAll(offices);
        offers.keySet().retainAll(offices);
    }

    public void removeHolder(String uuid) {
        holders.values().removeIf(holder -> holder.uuid().equals(uuid));
        offers.values().removeIf(holder -> holder.uuid().equals(uuid));
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        holders.forEach((office, holder) -> text.append(office).append('=').append(holder.name()).append(' ').append(holder.subject())
            .append(" since day ").append(holder.day()).append("; "));
        offers.forEach((office, holder) -> text.append(office).append(" offered to ").append(holder.name()).append("; "));
        return text.toString();
    }
}
