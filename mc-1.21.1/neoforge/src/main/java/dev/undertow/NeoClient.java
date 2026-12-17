package dev.undertow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="undertow",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class NeoClient {
    @EventBusSubscriber(modid="undertow",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(()->ItemProperties.register(Cylinder.ITEM,Undertow.id("fill"),
                    (stack,world,entity,seed)->Cylinder.level(stack)/4f));
        }
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
            DiveClient.registerKeys(event::register,PacketDistributor::sendToServer);
        }
    }

    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        DiveClient.reset();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        DiveClient.tick(Minecraft.getInstance());
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        DiveClient.hud(event.getGuiGraphics(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }
    @SubscribeEvent public static void rope(RenderLevelStageEvent event) {
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            DiveClient.rope(event.getCamera(),event.getPoseStack(),
                    Minecraft.getInstance().renderBuffers().bufferSource());
        }
    }
}
