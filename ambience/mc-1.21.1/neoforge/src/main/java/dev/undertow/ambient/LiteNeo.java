package dev.undertow.ambient;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@Mod(value="undertow_ambient",dist=Dist.CLIENT)
public final class LiteNeo {
    public LiteNeo(IEventBus modBus){
        modBus.addListener(this::keys);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::draw);
        NeoForge.EVENT_BUS.addListener(this::logout);
    }
    private void keys(RegisterKeyMappingsEvent event){AmbientClient.register(event::register);}
    private void tick(ClientTickEvent.Post event){AmbientClient.tick(Minecraft.getInstance());}
    private void draw(RenderGuiEvent.Post event){AmbientClient.hud(event.getGuiGraphics());}
    private void logout(ClientPlayerNetworkEvent.LoggingOut event){AmbientClient.disconnect();}
}
