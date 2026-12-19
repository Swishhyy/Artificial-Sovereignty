package com.swishhyy.artificialsovereignty.client;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.network.AdminSnapshot;
import com.swishhyy.artificialsovereignty.network.AdminView;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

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
    }
}
