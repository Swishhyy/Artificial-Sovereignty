package com.swishhyy.artificialsovereignty.client.modmenu;

import com.swishhyy.artificialsovereignty.client.config.SovereigntyConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu's Configure button. Mod Menu is optional: this "modmenu" entrypoint is only loaded by Mod
 * Menu itself, and no other class references Mod Menu, so the mod runs the same without it.
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return SovereigntyConfigScreen::create;
    }
}
