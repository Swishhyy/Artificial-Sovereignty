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
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public class ArtificialSovereigntyClient implements ClientModInitializer {
    private static final Gson GSON = new Gson();

    @Override public void onInitializeClient() {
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
        }));
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(ArtificialSovereignty.id("citizen_skins"),
            (ResourceManagerReloadListener) manager -> CitizenAppearance.clear());
    }
}
