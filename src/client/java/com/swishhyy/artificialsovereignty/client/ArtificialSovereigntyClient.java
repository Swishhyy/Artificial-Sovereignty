package com.swishhyy.artificialsovereignty.client;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.client.gui.AdminPanelState;
import com.swishhyy.artificialsovereignty.client.gui.FieldEditorScreen;
import com.swishhyy.artificialsovereignty.network.AdminSnapshot;
import com.swishhyy.artificialsovereignty.network.AdminView;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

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
    }
}
