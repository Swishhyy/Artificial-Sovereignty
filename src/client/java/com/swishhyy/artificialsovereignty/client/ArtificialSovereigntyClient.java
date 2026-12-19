package com.swishhyy.artificialsovereignty.client;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.client.skin.AppearanceBook;
import com.swishhyy.artificialsovereignty.client.skin.CitizenAppearance;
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
    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(AdminSnapshot.TYPE, (payload, context) -> {
            try {
                AdminView view = new Gson().fromJson(payload.json(), AdminView.class);
                if (view != null && view.kings() != null) context.client().setScreenAndShow(new SovereigntyScreen(view));
            } catch (RuntimeException ignored) {
                // Ignore malformed network views rather than crash the client.
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(AppearancePayload.TYPE, (payload, context) -> AppearanceBook.accept(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            AppearanceBook.clear();
            CitizenAppearance.clear();
        }));
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(ArtificialSovereignty.id("citizen_skins"),
            (ResourceManagerReloadListener) manager -> CitizenAppearance.clear());
    }
}
