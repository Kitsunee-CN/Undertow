package dev.undertow.mixin;

import dev.undertow.Flashlight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A battery update changes the stack data. Do not replay the equip animation every tick. */
@Mixin(ItemInHandRenderer.class)
abstract class FlashlightHand {
    @Shadow(aliases = "field_4047", remap = false) private ItemStack mainHandItem;
    @Shadow(aliases = "field_4048", remap = false) private ItemStack offHandItem;

    @Inject(method = {"tick", "method_3220"}, at = @At("HEAD"), remap = false)
    private void undertow$keepFlashlightSteady(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        if (main.getItem() instanceof Flashlight && mainHandItem.getItem() == main.getItem()) mainHandItem = main;
        if (off.getItem() instanceof Flashlight && offHandItem.getItem() == off.getItem()) offHandItem = off;
    }
}
