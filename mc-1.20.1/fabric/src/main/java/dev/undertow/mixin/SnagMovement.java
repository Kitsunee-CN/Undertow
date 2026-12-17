package dev.undertow.mixin;

import dev.undertow.DiveClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Clamp motion before vanilla collision resolution. Never lock looking or using items. */
@Mixin(ClientPlayerEntity.class)
abstract class SnagMovement {
    @ModifyVariable(method={"move","method_5784"},at=@At("HEAD"),argsOnly=true,ordinal=0,remap=false,require=1,allow=1)
    private Vec3d undertow$snag(Vec3d delta){
        return DiveClient.restrict(delta);
    }
}
