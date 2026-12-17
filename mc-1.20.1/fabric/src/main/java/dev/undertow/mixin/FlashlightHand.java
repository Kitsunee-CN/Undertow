package dev.undertow.mixin;

import dev.undertow.Flashlight;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A battery update changes the stack data. Do not replay the equip animation every tick. */
@Mixin(HeldItemRenderer.class)
abstract class FlashlightHand {
    @Shadow(aliases = "field_4047", remap = false) private ItemStack mainHand;
    @Shadow(aliases = "field_4048", remap = false) private ItemStack offHand;

    @Inject(method = {"updateHeldItems", "method_3220"}, at = @At("HEAD"), remap = false)
    private void undertow$keepFlashlightSteady(CallbackInfo ci) {
        var player = MinecraftClient.getInstance().player;
        if (player == null) return;
        var main = player.getMainHandStack();
        var off = player.getOffHandStack();
        if (main.getItem() instanceof Flashlight && mainHand.getItem() == main.getItem()) mainHand = main;
        if (off.getItem() instanceof Flashlight && offHand.getItem() == off.getItem()) offHand = off;
    }
}
