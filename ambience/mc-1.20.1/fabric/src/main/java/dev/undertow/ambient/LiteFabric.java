package dev.undertow.ambient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

public final class LiteFabric implements ClientModInitializer {
    @Override public void onInitializeClient(){
        AmbientClient.register(KeyBindingHelper::registerKeyBinding);
        ClientTickEvents.END_CLIENT_TICK.register(AmbientClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->AmbientClient.disconnect());
        HudRenderCallback.EVENT.register((ctx,dt)->AmbientClient.hud(ctx));
    }
}
