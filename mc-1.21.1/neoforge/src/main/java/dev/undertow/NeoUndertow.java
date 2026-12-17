package dev.undertow;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import static dev.undertow.Undertow.*;

@Mod("undertow")
public final class NeoUndertow {
    public NeoUndertow(IEventBus modBus) {
        modBus.addListener(this::register);
        modBus.addListener(this::network);
        modBus.addListener(this::creativeTab);
        canSend=p->p.connection!=null && p.connection.hasChannel(DivePacket.TYPE);
        send=PacketDistributor::sendToPlayer;

        var bus=NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent e)->commands(e.getDispatcher()));
        bus.addListener((BlockEvent.BreakEvent e)->{
            if(e.getLevel() instanceof Level w && !allowBreak(w,e.getPos(),e.getState()))e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.RightClickBlock e)->{
            if(useBlock(e.getEntity(),e.getLevel(),e.getHand(),e.getHitVec())==InteractionResult.FAIL) {
                e.setCancellationResult(InteractionResult.FAIL);
                e.setCanceled(true);
            }
        });
        bus.addListener((PlayerInteractEvent.RightClickItem e)->{
            if(blockBucket(e.getEntity(),e.getLevel(),e.getHand())) {
                e.setCancellationResult(InteractionResult.FAIL);
                e.setCanceled(true);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p)join(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p)disconnect(p);
        });
        bus.addListener((ServerTickEvent.Post e)->tick(e.getServer()));
        bus.addListener((ServerStoppedEvent e)->stopped());
    }

    private void register(RegisterEvent e) {
        e.register(Registries.BLOCK,id("cylinder"),()->Cylinder.BLOCK=new Cylinder());
        e.register(Registries.ITEM,id("cylinder"),()->Cylinder.ITEM=new CylinderItem(Cylinder.BLOCK));
        e.register(Registries.ITEM,id("rig"),()->RIG=createRig());
        e.register(Registries.ITEM,id("flashlight"),()->Flashlight.ITEM=new Flashlight());
        e.register(Registries.BLOCK_ENTITY_TYPE,id("cylinder"),()->Cylinder.TYPE=
            BlockEntityType.Builder.of(CylinderEntity::new,Cylinder.BLOCK).build(null));
        e.register(Registries.FEATURE,id("karst"),KarstFeature::new);
        e.register(Registries.SOUND_EVENT,registry->{
            for(int i=0;i<SOUNDS.length;i++) registry.register(id(SOUNDS[i]),AUDIO[i]);
        });
    }
    private void creativeTab(BuildCreativeModeTabContentsEvent e) {
        if(e.getTabKey()==TOOLS) { e.accept(RIG);e.accept(Cylinder.ITEM);e.accept(Flashlight.ITEM); }
    }
    private void network(RegisterPayloadHandlersEvent e) {
        // NeoForge dispatches these handlers on the main thread of the receiving side.
        var registrar=e.registrar("3");
        registrar.playToServer(Controls.TYPE,Controls.CODEC,(packet,ctx)->{
            if(ctx.player() instanceof ServerPlayer p)control(p,packet);
        });
        registrar.playToClient(DivePacket.TYPE,DivePacket.CODEC,(packet,ctx)->DiveClient.receive(packet));
    }
}
