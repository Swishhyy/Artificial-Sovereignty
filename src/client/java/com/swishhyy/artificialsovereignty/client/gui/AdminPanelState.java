package com.swishhyy.artificialsovereignty.client.gui;

import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminRequest;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.world.admin.AdminRequestLimiter;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Client-side panel state kept across screens: the latest view of each page, the selections, and
 * paced page requests. The server re-checks permission and bounds on every request.
 */
public final class AdminPanelState {
    /** Auto-refresh choices in seconds; zero means off. */
    public static final int[] AUTO_REFRESH_SECONDS = {0, 5, 15, 30};
    private static final int TICKS_PER_SECOND = 20;
    /** Margin over the server's wall-clock limit for network jitter. */
    private static final long REQUEST_SPACING_MILLIS = AdminRequestLimiter.MIN_INTERVAL_MILLIS + 100;
    /** A request with no answer after this long is sent again, once; the server may have dropped it. */
    private static final long RETRY_AFTER_MILLIS = 2_000;
    private static final int MAX_RETRIES = 1;
    private static final long NANOS_PER_MILLI = 1_000_000L;
    /** A reply older than this no longer counts as answering a request, so a later unsolicited view opens the panel. */
    private static final long REPLY_WINDOW_MILLIS = 5_000;
    /** Day filter value meaning "no bound", as the server expects. */
    public static final int NO_DAY = -1;
    /** Journal importance filters in cycling order; empty means all. */
    public static final String[] IMPORTANCE = {"", "important", "critical", "notable", "routine"};

    private static final Map<AdminPage, AdminView> VIEWS = new EnumMap<>(AdminPage.class);
    private static AdminPage tab = AdminPage.DASHBOARD;
    private static String king = "";
    private static String journalText = "";
    private static String journalCategory = "";
    private static String journalCitizen = "";
    private static String journalImportance = "";
    private static int journalFromDay = NO_DAY;
    private static int journalToDay = NO_DAY;
    private static String template = "";
    private static boolean journalMoreFilters;
    private static int autoRefreshIndex;
    private static AdminRequest queued;
    /** Last request sent and not yet answered by a view of its page, or null. */
    private static AdminRequest awaiting;
    private static long awaitingSinceMillis;
    private static int retries;
    private static long lastSendClockMillis = Long.MIN_VALUE / 2;
    private static int ticksSinceRefresh;
    private static long lastSentMillis = Long.MIN_VALUE / 2;

    private AdminPanelState() {}

    /** Stores a received view. Returns true when it answers a recent request rather than arriving unprompted. */
    public static boolean accept(AdminView view) {
        AdminPage page = AdminPage.parse(view.page());
        VIEWS.put(page, view);
        if (awaiting != null && AdminPage.parse(awaiting.page()) == page) awaiting = null;
        // Dashboards are not King-scoped and also arrive unasked after commands; they must not change the selection.
        if (page != AdminPage.DASHBOARD && !view.king().isEmpty()) king = view.king();
        boolean answered = System.currentTimeMillis() - lastSentMillis < REPLY_WINDOW_MILLIS;
        lastSentMillis = Long.MIN_VALUE / 2;
        return answered;
    }

    /** Forgets everything learned from a server, so nothing leaks into the next one. */
    public static void clear() {
        VIEWS.clear();
        tab = AdminPage.DASHBOARD;
        king = "";
        journalText = journalCategory = journalCitizen = journalImportance = template = "";
        journalFromDay = journalToDay = NO_DAY;
        queued = awaiting = null;
        retries = 0;
        lastSentMillis = lastSendClockMillis = Long.MIN_VALUE / 2;
    }

    public static AdminView view(AdminPage page) { return VIEWS.get(page); }
    public static AdminPage tab() { return tab; }
    public static void tab(AdminPage page) { tab = page; }
    public static String king() { return king; }
    public static void king(String id) { king = id; }
    public static boolean journalMoreFilters() { return journalMoreFilters; }
    public static void toggleJournalMoreFilters() { journalMoreFilters = !journalMoreFilters; }
    public static String journalText() { return journalText; }
    public static void journalText(String text) { journalText = text; }
    public static String journalCategory() { return journalCategory; }
    public static void journalCategory(String category) { journalCategory = category; }
    public static String journalCitizen() { return journalCitizen; }
    public static void journalCitizen(String uuid) { journalCitizen = uuid; }
    public static String journalImportance() { return journalImportance; }
    public static void cycleJournalImportance() {
        int index = java.util.Arrays.asList(IMPORTANCE).indexOf(journalImportance);
        journalImportance = IMPORTANCE[(index + 1) % IMPORTANCE.length];
    }
    public static int journalFromDay() { return journalFromDay; }
    public static int journalToDay() { return journalToDay; }
    /** Sets the day range; blank or unparsable text clears that bound. */
    public static void journalDays(String from, String to) {
        journalFromDay = day(from);
        journalToDay = day(to);
    }
    /** Template drawn as a graph on the Templates tab, or empty for the template list. */
    public static String template() { return template; }
    public static void template(String id) { template = id; }
    public static int autoRefreshSeconds() { return AUTO_REFRESH_SECONDS[autoRefreshIndex]; }
    public static void cycleAutoRefresh() { autoRefreshIndex = (autoRefreshIndex + 1) % AUTO_REFRESH_SECONDS.length; }

    /** Asks for the current tab from {@code offset}; sent at once or on the next allowed tick. */
    public static void request(int offset) {
        boolean journal = tab == AdminPage.JOURNAL;
        String subject = journal ? journalCitizen : tab == AdminPage.TEMPLATES ? template : "";
        queued = new AdminRequest(tab.wireName(), king, offset, journal ? journalText : "", journal ? journalCategory : "",
            subject, journal ? journalImportance : "", journal ? journalFromDay : NO_DAY, journal ? journalToDay : NO_DAY);
        ticksSinceRefresh = 0;
        retries = 0;
        flush();
    }

    /** Called every client tick while the panel is open. */
    public static void tick() {
        ticksSinceRefresh++;
        if (awaiting != null && queued == null && clockMillis() - awaitingSinceMillis >= RETRY_AFTER_MILLIS) {
            if (retries < MAX_RETRIES) {
                retries++;
                queued = awaiting;
            }
            awaiting = null;
        }
        int auto = autoRefreshSeconds();
        if (auto > 0 && queued == null && ticksSinceRefresh >= auto * TICKS_PER_SECOND) {
            AdminView current = VIEWS.get(tab);
            request(current == null ? 0 : current.offset());
        }
        flush();
    }

    private static int day(String text) {
        try {
            int day = Integer.parseInt(text.strip());
            return day < 0 ? NO_DAY : day;
        } catch (NumberFormatException blank) {
            return NO_DAY;
        }
    }

    private static void flush() {
        long now = clockMillis();
        if (queued == null || now - lastSendClockMillis < REQUEST_SPACING_MILLIS || !ClientPlayNetworking.canSend(AdminRequest.TYPE)) return;
        ClientPlayNetworking.send(queued);
        awaiting = queued;
        awaitingSinceMillis = now;
        queued = null;
        lastSendClockMillis = now;
        lastSentMillis = System.currentTimeMillis();
    }

    private static long clockMillis() { return System.nanoTime() / NANOS_PER_MILLI; }
}
