package dev.undertow.mixin;

import dev.undertow.DiveClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Clamp motion before vanilla collision resolution. Never lock looking or using items. */
@Mixin(LocalPlayer.class)
abstract class SnagMovement {
    @ModifyVariable(method={"move","method_5784"},at=@At("HEAD"),argsOnly=true,ordinal=0,remap=false,require=1,allow=1)
    private Vec3 undertow$snag(Vec3 delta){
        return DiveClient.restrict(delta);
    }
}
