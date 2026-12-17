package dev.undertow.ambient.mixin;

import dev.undertow.ambient.AmbientClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
abstract class AmbientFog {
    @Inject(method={"setupFog","method_3211"},at=@At("TAIL"),remap=false)
    private static void undertow$ambient(Camera cam, FogRenderer.FogMode kind, float far, boolean thick, float delta, CallbackInfo ci) {
        if(cam.getFluidInCamera()!=FogType.WATER)return;
        AmbientClient.fog();
    }
}
