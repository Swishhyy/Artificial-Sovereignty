package com.swishhyy.artificialsovereignty.client.map;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import xaero.common.XaeroMinimapSession;
import xaero.common.minimap.highlight.ChunkHighlighter;
import xaero.hud.minimap.info.render.compile.InfoDisplayCompiler;

/** Kingdom claims on Xaero's Minimap. Loaded only when that mod is installed. */
public final class XaeroMinimapClaims extends ChunkHighlighter {
    public XaeroMinimapClaims() {
        super(true);
        ArtificialSovereignty.LOGGER.info("Kingdom claims added to Xaero's Minimap");
    }

    /** Asks the minimap to redraw its highlights, as its own claims support does on a change. */
    static void refresh() {
        try {
            XaeroMinimapSession session = XaeroMinimapSession.getCurrentSession();
            if (session == null || session.getMinimapProcessor() == null || session.getMinimapProcessor().getMinimapWriter() == null) return;
            var handler = session.getMinimapProcessor().getMinimapWriter().getDimensionHighlightHandler();
            if (handler != null) handler.requestRefresh();
        } catch (RuntimeException | LinkageError changedXaero) {
            ArtificialSovereignty.LOGGER.warn("Could not refresh claims on Xaero's Minimap: {}", changedXaero.toString());
        }
    }

    @Override protected int[] getColors(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.colors(level, chunkX, chunkZ, resultStore);
    }

    @Override public boolean regionHasHighlights(ResourceKey<Level> level, int regionX, int regionZ) {
        return ClaimMap.inRegion(level, regionX, regionZ);
    }

    @Override public boolean chunkIsHighlit(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.at(level, chunkX, chunkZ) != null;
    }

    @Override public void addChunkHighlightTooltips(InfoDisplayCompiler compiler, ResourceKey<Level> level, int chunkX, int chunkZ, int width) {
        Component tooltip = ClaimMap.tooltip(level, chunkX, chunkZ);
        if (tooltip != null) compiler.addLine(tooltip);
    }
}
