package dev.undertow.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.undertow.DiveClient;
import dev.undertow.ambient.AmbientClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
abstract class WaterFog {
    @Inject(method={"setupFog","method_3211"},at=@At("TAIL"),remap=false)
    private static void undertow$haze(Camera cam, FogRenderer.FogMode kind, float far, boolean thick, float delta, CallbackInfo ci) {
        if(cam.getFluidInCamera()!=FogType.WATER) return;
        if(!DiveClient.diving){AmbientClient.fog();return;}
        float s=DiveClient.mud, v=DiveClient.range, l=DiveClient.beam;
        RenderSystem.setShaderFogStart(.12f*v);
        RenderSystem.setShaderFogEnd(v);
        RenderSystem.setShaderFogColor(.012f+.14f*s*l,.025f+.059f*l+.076f*s*l,.041f+.076f*l+.007f*s*l);
    }
}
