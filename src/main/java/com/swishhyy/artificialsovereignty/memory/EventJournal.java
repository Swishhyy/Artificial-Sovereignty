package com.swishhyy.artificialsovereignty.memory;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A King's memory as readable Markdown in the world's data folder:
 * <pre>
 * memory/&lt;king&gt;/short-term/day-0001.md   every event of that day; oldest days are cleared past the cap
 * memory/&lt;king&gt;/long-term/history.md       turning points and important decisions (never cleared)
 * memory/&lt;king&gt;/long-term/misc.md          other notable events (never cleared)
 * memory/&lt;king&gt;/long-term/day-summaries.md one line per cleared day (never cleared)
 * </pre>
 * Places, relations and crafting are snapshot files written at each save. Each event is one bullet,
 * {@code - <time> day <n> [<category>] <summary>}, so the files read well and parse reliably.
 */
public final class EventJournal {
    /** Under the world's data directory. */
    public static final String DIRECTORY = "artificial-sovereignty/memory";
    public static final String SHORT_TERM = "short-term";
    public static final String LONG_TERM = "long-term";
    public static final String HISTORY = "history.md";
    public static final String MISC = "misc.md";
    private static final Pattern LINE = Pattern.compile("^- (\\S+) day (-?\\d+) \\[([a-z0-9_]+)] (.*)$");
    private static final Pattern DAY_FILE = Pattern.compile("day-(\\d+)\\.md");
    /** Decisions that shape the kingdom; kept in history alongside every critical event. */
    private static final Set<String> HISTORY_CATEGORIES = Set.of("founding", "spawn", "identity", "government", "plan", "lesson",
        "appointment", "membership", "rebellion_ended", "leadership_challenge", "factions", "project", "outpost", "zones",
        "military", "treaty", "stance", "sanctions", "diplomacy", "justice", "trial", "prison", "player_agreement", "starvation",
        "population", "decision_rolled_back", "history");
    /** Useful in the day files and debug report, but noise in permanent memory. */
    private static final Set<String> NOT_KEPT = Set.of("decision_note", "decision_rejected", "recruitment_status",
        "adopted", "scouting", "settle_failed", "stuck", "job_stalled", "roster_repaired", "roster_unresolved", "items_missing",
        "provider_budget_exhausted", "diplomacy_undelivered", "overview", "description", "defaults", "storage", "recipe_learned");
    private final Path kingDirectory;
    private final String kingId;
    private final long detailedBytes;

    /** {@code day} is null in events whose day is unknown. */
    public record Event(String timestamp, String kingId, Long day, String category, String summary) {}

    /** The newest events read; {@code truncated} when older events exist that were not read. */
    public record Tail(List<Event> events, int unreadable, boolean truncated) {}

    public EventJournal(Path directory, String kingId) {
        this(directory, kingId, MemorySettings.active().detailedBytes());
    }

    /** A journal that keeps about {@code detailedBytes} of short-term day files. */
    public EventJournal(Path directory, String kingId, long detailedBytes) {
        if (kingId == null || !kingId.matches("[a-zA-Z0-9_-]{1,40}")) throw new IllegalArgumentException("Unsafe king ID");
        this.kingId = kingId;
        this.detailedBytes = detailedBytes;
        kingDirectory = directory.resolve(kingId);
    }

    public Path shortTerm() {
        return kingDirectory.resolve(SHORT_TERM);
    }

    public Path longTerm() {
        return kingDirectory.resolve(LONG_TERM);
    }

    public void append(String kingId, long day, String category, String summary) throws IOException {
        append(line(Instant.now(), kingId, day, category, summary));
    }

    /** One memory bullet; build it when the event happens so a queued write keeps the event's time. */
    public static String line(Instant time, String kingId, long day, String category, String summary) {
        String safe = category == null || !category.matches("[a-z0-9_]+") ? "note" : category;
        return "- " + time + " day " + day + " [" + safe + "] " + oneLine(summary) + "\n";
    }

    static String oneLine(String text) {
        return text == null ? "" : text.replace('\r', ' ').replace('\n', ' ').strip();
    }

    /** Appends a bullet from {@link #line} to its day file, and to a long-term file when the event is worth keeping. */
    public synchronized void append(String line) throws IOException {
        Event event = parse(line.strip(), kingId);
        long day = event == null ? 0 : Math.max(0, event.day());
        Path file = dayFile(day);
        boolean newDay = !Files.exists(file);
        Files.createDirectories(file.getParent());
        if (newDay) Files.writeString(file, "# Day " + day + "\n\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        String longTerm = event == null ? null : longTermFile(event.category());
        if (longTerm != null) appendLongTerm(longTerm, line);
        if (newDay) enforceCap();
    }

    /** Which long-term file keeps an event of this category, or null when only the day file does. */
    static String longTermFile(String category) {
        if (category == null || NOT_KEPT.contains(category)) return null;
        if (HISTORY_CATEGORIES.contains(category) || EventImportance.of(category) == EventImportance.CRITICAL) return HISTORY;
        return EventImportance.of(category) == EventImportance.NOTABLE ? MISC : null;
    }

    private void appendLongTerm(String name, String line) throws IOException {
        Path file = longTerm().resolve(name);
        Files.createDirectories(file.getParent());
        if (!Files.exists(file)) Files.writeString(file, "# " + (name.equals(HISTORY) ? "History" : "Other memories") + "\n\n",
            StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    Path dayFile(long day) {
        return shortTerm().resolve(String.format(java.util.Locale.ROOT, "day-%04d.md", day));
    }

    /** Short-term day files, oldest first. */
    List<Path> dayFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(shortTerm())) return files;
        try (var listing = Files.list(shortTerm())) {
            listing.filter(path -> DAY_FILE.matcher(path.getFileName().toString()).matches()).forEach(files::add);
        }
        files.sort(java.util.Comparator.comparingLong(EventJournal::dayOf));
        return files;
    }

    private static long dayOf(Path file) {
        Matcher matcher = DAY_FILE.matcher(file.getFileName().toString());
        return matcher.matches() ? Long.parseLong(matcher.group(1)) : -1;
    }

    /** Past the short-term cap, the oldest days become one-line summaries in long-term memory and are deleted. */
    private void enforceCap() throws IOException {
        List<Path> files = dayFiles();
        long total = 0;
        for (Path file : files) total += Files.size(file);
        for (int index = 0; total > detailedBytes && index < files.size() - 1; index++) {
            Path oldest = files.get(index);
            total -= Files.size(oldest);
            DailySummaries.fold(dayOf(oldest), readEvents(oldest), DailySummaries.file(longTerm()));
            Files.delete(oldest);
        }
    }

    private List<Event> readEvents(Path file) throws IOException {
        List<Event> events = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (String text; (text = reader.readLine()) != null; ) {
                Event event = parse(text, kingId);
                if (event != null) events.add(event);
            }
        }
        return events;
    }

    /** One bullet, or null for headings, blank lines and anything else. */
    static Event parse(String line, String kingId) {
        Matcher matcher = LINE.matcher(line);
        if (!matcher.matches()) return null;
        return new Event(matcher.group(1), kingId, Long.parseLong(matcher.group(2)), matcher.group(3), matcher.group(4));
    }

    /**
     * Searches everything remembered: day summaries and long-term files, then every short-term day, keeping the newest
     * {@code query.limit()} matches. Events written before {@code floor} (a successor's memory reset) are skipped, and so
     * are the day summaries when there is a floor. Reads up to the short-term cap from disk, so call it off the server thread.
     */
    public synchronized Tail search(RecallQuery query, Instant floor) throws IOException {
        ArrayDeque<Event> newest = new ArrayDeque<>();
        int unreadable = 0;
        if (floor == null) for (DailySummaries.Day day : DailySummaries.read(DailySummaries.file(longTerm())))
            keep(newest, query, new Event(Instant.EPOCH.toString(), kingId, day.day(), "day_summary",
                KingdomMemory.truncate(day.text(), KingdomMemory.MAX_SUMMARY)));
        List<Path> files = new ArrayList<>(List.of(longTerm().resolve(HISTORY), longTerm().resolve(MISC)));
        files.addAll(dayFiles());
        for (Path file : files) {
            if (!Files.exists(file)) continue;
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                for (String text; (text = reader.readLine()) != null; ) {
                    if (!text.startsWith("- ")) continue;
                    Event event = parse(text, kingId);
                    if (event == null) unreadable++;
                    else if (floor == null || written(event, floor)) keep(newest, query, event);
                }
            } catch (java.nio.file.NoSuchFileException cleared) {
                // Folded into the day summaries while this search ran.
            }
        }
        return new Tail(new ArrayList<>(newest), unreadable, false);
    }

    private static boolean written(Event event, Instant floor) {
        try {
            return Instant.parse(event.timestamp()).compareTo(floor) >= 0;
        } catch (java.time.format.DateTimeParseException badTime) {
            return false;
        }
    }

    private static void keep(ArrayDeque<Event> newest, RecallQuery query, Event event) {
        MemoryEvent candidate = new MemoryEvent(event.day() == null ? MemoryEvent.UNKNOWN_DAY : event.day(), event.category(), event.summary());
        if (!query.matches(candidate)) return;
        newest.addLast(event);
        if (newest.size() > query.limit()) newest.removeFirst();
    }

    /** The newest events, reading day files from the latest back until at least {@code maxBytes} have been read. */
    public synchronized Tail tail(int maxBytes) throws IOException {
        List<Path> files = dayFiles();
        ArrayDeque<List<Event>> days = new ArrayDeque<>();
        long read = 0;
        int index = files.size() - 1;
        for (; index >= 0 && read < maxBytes; index--) {
            read += Files.size(files.get(index));
            days.addFirst(readEvents(files.get(index)));
        }
        List<Event> events = new ArrayList<>();
        days.forEach(events::addAll);
        boolean truncated = index >= 0;
        // A long day can overshoot; keep roughly the newest maxBytes of it.
        int first = 0;
        for (long excess = read - maxBytes; excess > 0 && first < events.size(); first++) excess -= events.get(first).summary().length() + 48;
        if (first > 0) truncated = true;
        return new Tail(new ArrayList<>(events.subList(first, events.size())), 0, truncated);
    }
}
