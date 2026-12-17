package dev.undertow;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry;

public final class FabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        FabricModelPredicateProviderRegistry.register(Cylinder.ITEM,Undertow.id("fill"),
                (stack,world,entity,seed)->Cylinder.level(stack)/4f);
        DiveClient.registerKeys(KeyBindingHelper::registerKeyBinding,packet->{
            if(ClientPlayNetworking.canSend(Controls.TYPE)) ClientPlayNetworking.send(packet);
        });
        ClientPlayNetworking.registerGlobalReceiver(DivePacket.TYPE,(packet,context)->{
            if(context.client().player==context.player()) DiveClient.receive(packet);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->DiveClient.reset());
        ClientTickEvents.END_CLIENT_TICK.register(DiveClient::tick);
        HudRenderCallback.EVENT.register((graphics,time)->
                DiveClient.hud(graphics,time.getGameTimeDeltaPartialTick(false)));
        WorldRenderEvents.AFTER_ENTITIES.register(context->
                DiveClient.rope(context.camera(),context.matrixStack(),context.consumers()));
    }
}
