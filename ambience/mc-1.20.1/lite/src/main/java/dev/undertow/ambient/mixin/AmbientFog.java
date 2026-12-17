package dev.undertow.ambient.mixin;

import dev.undertow.ambient.AmbientClient;
import net.minecraft.client.render.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackgroundRenderer.class)
abstract class AmbientFog {
    @Inject(method={"applyFog","method_3211"},at=@At("TAIL"),remap=false)
    private static void undertow$ambient(Camera cam, BackgroundRenderer.FogType kind, float far, boolean thick, float delta, CallbackInfo ci) {
        if(cam.getSubmersionType()!=CameraSubmersionType.WATER)return;
        AmbientClient.fog();
    }
}
