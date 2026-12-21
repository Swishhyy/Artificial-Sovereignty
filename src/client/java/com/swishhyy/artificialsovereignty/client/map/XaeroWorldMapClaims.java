package com.swishhyy.artificialsovereignty.client.map;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import xaero.map.WorldMapSession;
import xaero.map.highlight.ChunkHighlighter;

import java.util.List;
import java.util.Set;

/** Kingdom claims on Xaero's World Map. Loaded only when that mod is installed. */
public final class XaeroWorldMapClaims extends ChunkHighlighter {
    public XaeroWorldMapClaims() {
        super(true);
        ArtificialSovereignty.LOGGER.info("Kingdom claims added to Xaero's World Map");
    }

    /** Drops Xaero's cached region highlights in these dimensions, as its own claims support does on a change. */
    static void refresh(Set<String> dimensions) {
        try {
            WorldMapSession session = WorldMapSession.getCurrentSession();
            if (session == null || session.getMapProcessor() == null || session.getMapProcessor().getMapWorld() == null) return;
            for (String dimension : dimensions) {
                var mapDimension = session.getMapProcessor().getMapWorld().getDimension(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dimension)));
                if (mapDimension != null && mapDimension.getHighlightHandler() != null) mapDimension.getHighlightHandler().clearCachedHashes();
            }
        } catch (RuntimeException | LinkageError changedXaero) {
            ArtificialSovereignty.LOGGER.warn("Could not refresh claims on Xaero's World Map: {}", changedXaero.toString());
        }
    }

    @Override protected int[] getColors(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.colors(level, chunkX, chunkZ, resultStore);
    }

    @Override public int calculateRegionHash(ResourceKey<Level> level, int regionX, int regionZ) {
        return ClaimMap.inRegion(level, regionX, regionZ) ? ClaimMap.revision() * 31 + 1 : 0;
    }

    @Override public boolean regionHasHighlights(ResourceKey<Level> level, int regionX, int regionZ) {
        return ClaimMap.inRegion(level, regionX, regionZ);
    }

    @Override public boolean chunkIsHighlit(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.at(level, chunkX, chunkZ) != null;
    }

    @Override public Component getChunkHighlightSubtleTooltip(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.tooltip(level, chunkX, chunkZ);
    }

    @Override public Component getChunkHighlightBluntTooltip(ResourceKey<Level> level, int chunkX, int chunkZ) {
        return ClaimMap.tooltip(level, chunkX, chunkZ);
    }

    @Override public void addMinimapBlockHighlightTooltips(List<Component> tooltips, ResourceKey<Level> level, int blockX, int blockZ, int width) {
        Component tooltip = ClaimMap.tooltip(level, blockX >> 4, blockZ >> 4);
        if (tooltip != null) tooltips.add(tooltip);
    }
}
