package com.swishhyy.artificialsovereignty.world.loading;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Keeps kingdoms simulated with no player nearby, through short chunk tickets the game refreshes like an ender
 * pearl's: a claim's centre and each loaded body. A ticket that stops being refreshed expires on its own, so a
 * dead citizen, a fallen kingdom or a setting turned off releases its chunks without bookkeeping. Not saved.
 */
public final class KingdomChunks {
    /** Ticks between refreshes; tickets last three refreshes so one slow pass does not drop a kingdom. */
    public static final int REFRESH_TICKS = 100;
    /** Ticket levels count down from a full chunk; two more levels make the inner chunks entity-ticking. */
    private static final int ENTITY_TICKING_MARGIN = 2;
    private static TicketType ticket;

    private KingdomChunks() {}

    /** Registers the ticket type; call once from mod initialisation, before registries freeze. */
    public static void register() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, ArtificialSovereignty.id("kingdom"),
            new TicketType(REFRESH_TICKS * 3L, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
    }

    /** Keeps the chunks within {@code radius} chunks of block x,z simulated for the next few refreshes. */
    public static void keep(ServerLevel level, int blockX, int blockZ, int radius) {
        if (ticket == null || level == null || radius <= 0) return;
        level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(blockX >> 4, blockZ >> 4), radius + ENTITY_TICKING_MARGIN);
    }
}
