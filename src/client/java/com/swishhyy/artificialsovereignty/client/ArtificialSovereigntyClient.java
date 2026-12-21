package com.swishhyy.artificialsovereignty.client;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.client.skin.AppearanceBook;
import com.swishhyy.artificialsovereignty.client.skin.CitizenAppearance;
import com.swishhyy.artificialsovereignty.client.gui.AdminPanelState;
import com.swishhyy.artificialsovereignty.client.gui.FieldEditorScreen;
import com.swishhyy.artificialsovereignty.network.AdminSnapshot;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.network.AppearancePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public class ArtificialSovereigntyClient implements ClientModInitializer {
    private static final Gson GSON = new Gson();
    /** scripts/client-smoke.sh waits for this exact line; keep them in sync. */
    public static final String READY_LOG_LINE = "Artificial Sovereignty client ready (title screen shown)";
    private static boolean readyLogged;

    @Override public void onInitializeClient() {
        net.minecraft.client.renderer.entity.EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
            com.swishhyy.artificialsovereignty.entity.ModEntities.CITIZEN, com.swishhyy.artificialsovereignty.client.render.CitizenRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(AdminSnapshot.TYPE, (payload, context) -> {
            AdminView view;
            try {
                view = GSON.fromJson(payload.json(), AdminView.class).normalized();
            } catch (RuntimeException malformed) {
                ArtificialSovereignty.LOGGER.warn("Ignoring a malformed admin panel view from the server", malformed);
                return;
            }
            boolean answered = AdminPanelState.accept(view);
            var screen = context.client().gui.screen();
            if (screen instanceof SovereigntyScreen panel) panel.viewArrived(view);
            // A reply to a closed panel's request must not reopen it; editors keep their place.
            else if (!answered && !(screen instanceof FieldEditorScreen) && !(screen instanceof DiagnosticsScreen))
                context.client().setScreenAndShow(new SovereigntyScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(AppearancePayload.TYPE, (payload, context) -> AppearanceBook.accept(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.swishhyy.artificialsovereignty.network.ClaimMapPayload.TYPE,
            (payload, context) -> com.swishhyy.artificialsovereignty.client.map.ClaimMap.accept(payload.json()));
        ClientPlayNetworking.registerGlobalReceiver(com.swishhyy.artificialsovereignty.network.KingMapPayload.TYPE,
            (payload, context) -> com.swishhyy.artificialsovereignty.client.map.ClaimMap.acceptKings(payload.json()));
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> com.swishhyy.artificialsovereignty.client.map.ClaimMap.clear());
        ClientPlayNetworking.registerGlobalReceiver(com.swishhyy.artificialsovereignty.network.KingdomViewPayload.TYPE, (payload, context) -> {
            com.swishhyy.artificialsovereignty.players.PlayerView view;
            try {
                view = com.swishhyy.artificialsovereignty.players.PlayerView.fromJson(payload.json());
            } catch (RuntimeException malformed) {
                ArtificialSovereignty.LOGGER.warn("Ignoring a malformed kingdom view from the server", malformed);
                return;
            }
            if (view != null && view.sections() != null) context.client().setScreenAndShow(new KingdomScreen(view));
        });
        ClientPlayNetworking.registerGlobalReceiver(com.swishhyy.artificialsovereignty.network.AppearanceDetailPayload.TYPE,
            (payload, context) -> AppearanceBook.accept(payload));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> UpdateNotice.show(client)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            AppearanceBook.clear();
            CitizenAppearance.clear();
            AdminPanelState.clear();
        }));
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(ArtificialSovereignty.id("citizen_skins"),
            (ResourceManagerReloadListener) manager -> CitizenAppearance.clear());
        // The title screen opens only after the initial resource reload, so this proves a full client start.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (readyLogged || !(screen instanceof TitleScreen)) return;
            readyLogged = true;
            ArtificialSovereignty.LOGGER.info(READY_LOG_LINE);
        });
    }
}
