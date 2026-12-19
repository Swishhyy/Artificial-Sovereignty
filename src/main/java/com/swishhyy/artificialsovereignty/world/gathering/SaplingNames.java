package com.swishhyy.artificialsovereignty.world.gathering;

/** Maps a vanilla-style log ID path to the sapling item that regrows it. Minecraft-free. */
public final class SaplingNames {
    private SaplingNames() {}

    /** Returns the sapling path for a log path such as {@code oak_log}, or null if none applies. */
    public static String forLog(String logPath) {
        if (logPath == null || !logPath.endsWith("_log") || logPath.startsWith("stripped_")) return null;
        String wood = logPath.substring(0, logPath.length() - "_log".length());
        if (wood.isEmpty()) return null;
        return wood.equals("mangrove") ? "mangrove_propagule" : wood + "_sapling";
    }
}
