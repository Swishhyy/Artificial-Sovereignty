package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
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
        var configuration = ModConfiguration.load(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID));
        LOGGER.info("Artificial Sovereignty initialized. {} configured kings ({} enabled). LLM calls and world simulation are not started by the foundation.",
            configuration.kings().size(), configuration.kings().stream().filter(ModConfiguration.King::enabled).count());
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
