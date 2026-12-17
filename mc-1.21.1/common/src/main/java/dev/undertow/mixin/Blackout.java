package dev.undertow.mixin;

import dev.undertow.DiveClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class Blackout {
    // After the optional vanilla HUD, before screens. F1 may hide the readout, never the fade.
    @Inject(method={"render(Lnet/minecraft/client/DeltaTracker;Z)V","method_3192(Lnet/minecraft/class_9779;Z)V"},at={
        @At(value="INVOKE",target="Lnet/minecraft/client/Minecraft;getOverlay()Lnet/minecraft/client/gui/screens/Overlay;",ordinal=0,remap=false),
        @At(value="INVOKE",target="Lnet/minecraft/class_310;method_18506()Lnet/minecraft/class_4071;",ordinal=0,remap=false)
    },remap=false,require=1,allow=1)
    private void undertow$blackout(DeltaTracker delta,boolean renderWorld,CallbackInfo ci) {
        if(renderWorld)DiveClient.blackout(delta.getGameTimeDeltaPartialTick(false));
    }
}