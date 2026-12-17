package dev.undertow;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.levelgen.GenerationStep;

import static dev.undertow.Undertow.*;

public final class FabricUndertow implements ModInitializer {
    @Override public void onInitialize() {
        Cylinder.BLOCK=Registry.register(BuiltInRegistries.BLOCK,id("cylinder"),new Cylinder());
        Cylinder.ITEM=Registry.register(BuiltInRegistries.ITEM,id("cylinder"),new CylinderItem(Cylinder.BLOCK));
        Cylinder.TYPE=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("cylinder"),
            FabricBlockEntityTypeBuilder.create(CylinderEntity::new,Cylinder.BLOCK).build());
        RIG=Registry.register(BuiltInRegistries.ITEM,id("rig"),createRig());
        Flashlight.ITEM=Registry.register(BuiltInRegistries.ITEM,id("flashlight"),new Flashlight());
        for(int i=0;i<SOUNDS.length;i++) Registry.register(BuiltInRegistries.SOUND_EVENT,id(SOUNDS[i]),AUDIO[i]);
        ItemGroupEvents.modifyEntriesEvent(TOOLS).register(e->{ e.accept(RIG);e.accept(Cylinder.ITEM);e.accept(Flashlight.ITEM); });
        Registry.register(BuiltInRegistries.FEATURE,id("karst"),new KarstFeature());
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),GenerationStep.Decoration.UNDERGROUND_DECORATION,
            ResourceKey.create(Registries.PLACED_FEATURE,id("karst")));

        PayloadTypeRegistry.playC2S().register(Controls.TYPE,Controls.CODEC);
        PayloadTypeRegistry.playS2C().register(DivePacket.TYPE,DivePacket.CODEC);
        canSend=p->ServerPlayNetworking.canSend(p,DivePacket.TYPE);
        send=ServerPlayNetworking::send;
        ServerPlayNetworking.registerGlobalReceiver(Controls.TYPE,(packet,ctx)->control(ctx.player(),packet));
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->commands(dispatcher));
        PlayerBlockBreakEvents.BEFORE.register((w,p,pos,state,be)->allowBreak(w,pos,state));
        UseBlockCallback.EVENT.register(Undertow::useBlock);
        UseItemCallback.EVENT.register((p,w,hand)->blockBucket(p,w,hand)
            ? InteractionResultHolder.fail(p.getItemInHand(hand)) : InteractionResultHolder.pass(p.getItemInHand(hand)));
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->join(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->disconnect(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(Undertow::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server->stopped());
    }
}
