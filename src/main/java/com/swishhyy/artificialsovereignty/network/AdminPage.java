package com.swishhyy.artificialsovereignty.network;

import java.util.Locale;

/** Pages of the operator panel. Shared by client and server; Minecraft-free. */
public enum AdminPage {
    DASHBOARD("Dashboard"),
    KINGS("Kings"),
    PROVIDERS("Providers"),
    CIVILIZATION("Civilization"),
    CITIZENS("Citizens"),
    /** Citizen jobs: the King's behavior templates. The wire name stays "templates" for compatibility. */
    TEMPLATES("Jobs"),
    BLUEPRINTS("Blueprints"),
    JOURNAL("Journal"),
    PERFORMANCE("Performance"),
    SETTINGS("Settings");

    private final String label;

    AdminPage(String label) { this.label = label; }

    public String label() { return label; }

    public String wireName() { return name().toLowerCase(Locale.ROOT); }

    /** @throws IllegalArgumentException for an unknown page name */
    public static AdminPage parse(String wireName) {
        for (AdminPage page : values()) if (page.wireName().equals(wireName)) return page;
        throw new IllegalArgumentException("Unknown admin page");
    }
}
