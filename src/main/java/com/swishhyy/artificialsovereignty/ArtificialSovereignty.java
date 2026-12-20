package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.update.UpdateService;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ArtificialSovereignty implements ModInitializer {
    public static final String MOD_ID = "artificial-sovereignty";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        var configDirectory = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
        ModConfiguration config = ModConfiguration.load(configDirectory);
        com.swishhyy.artificialsovereignty.entity.ModEntities.register();
        com.swishhyy.artificialsovereignty.world.loading.KingdomChunks.register();
        SovereigntyGame.install(configDirectory, config);
        UpdateService.install(configDirectory);
        LOGGER.info("Artificial Sovereignty loaded. Kings: {}, enabled: {}",
            config.kings().size(), config.kings().stream().filter(ModConfiguration.King::enabled).count());
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
