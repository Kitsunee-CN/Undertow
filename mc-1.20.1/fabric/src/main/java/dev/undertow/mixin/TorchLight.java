package dev.undertow.mixin;

import dev.undertow.DiveClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightmapTextureManager.class)
abstract class TorchLight {
    @Inject(method={"getBrightness","method_23284"}, at=@At("RETURN"), cancellable=true,remap=false)
    private static void undertow$lamp(DimensionType dim, int light, CallbackInfoReturnable<Float> result) {
        if(DiveClient.diving && DiveClient.beam>0) {
            float base=result.getReturnValue();
            result.setReturnValue(base+(1-base)*.32f*DiveClient.beam);
        }
    }
}