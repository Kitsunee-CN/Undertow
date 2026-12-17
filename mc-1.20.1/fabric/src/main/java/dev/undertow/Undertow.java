package dev.undertow;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.*;

import static net.minecraft.server.command.CommandManager.literal;

public final class Undertow implements ModInitializer {
    public static Identifier id(String path) {return new Identifier("undertow",path);}
    public static final Identifier SYNC=id("dive_v3"), CONTROL=id("controls_v3");
    public static final String[] SOUNDS=DiveFrame.SOUNDS;
    public static final SoundEvent[] AUDIO=Arrays.stream(SOUNDS).map(n->SoundEvent.of(id(n))).toArray(SoundEvent[]::new);
    private static final Map<UUID,Session> ACTIVE=new HashMap<>();
    static void message(ServerPlayerEntity p,String key,Object... args) {
        p.sendMessage(Text.translatable("undertow."+key,args).formatted(Formatting.AQUA),false);
    }
    public static final Item RIG=new Item(new Item.Settings().maxCount(1)) {
        @Override public TypedActionResult<ItemStack> use(World w,PlayerEntity u,Hand h) {
            ItemStack stack=u.getStackInHand(h);
            if(u instanceof ServerPlayerEntity p) {
                if(p.isSubmergedInWater() || p.isSpectator()) message(p,"dry");
                else if(ACTIVE.containsKey(p.getUuid())) {
                    if(ACTIVE.get(p.getUuid()).origin==null) {stop(p);message(p,"off");}
                    else message(p,"leave");
                } else if(ServerPlayNetworking.canSend(p,SYNC)) {
                    ACTIVE.put(p.getUuid(),new Session(p,null,stack));message(p,"ready");
                } else message(p,"client");
                u.getItemCooldownManager().set(this,12);
            }
            return TypedActionResult.success(stack,w.isClient);
        }
    };
    static float supply(ServerPlayerEntity p,float available) {
        Session s=ACTIVE.get(p.getUuid());
        if(s==null || s.player!=p || !p.isAlive() || p.isSpectator() || !s.readyForSupply()) {
            message(p,"cylinder.disconnected");
            return 0;
        }
        float taken=s.d.takeGas(available);
        if(taken<=0) {message(p,"cylinder.full");return 0;}
        p.setAir(p.getMaxAir());
        s.save();
        s.sound|=1;
        s.sync();
        message(p,"cylinder.supplied",MathHelper.ceil(s.d.gas*100/Dive.CAPACITY),
            MathHelper.ceil((available-taken)*100/Cylinder.CAPACITY));
        return taken;
    }
    private static void stop(ServerPlayerEntity p) {
        var session=ACTIVE.remove(p.getUuid());
        if(session!=null) session.save();
        if(ServerPlayNetworking.canSend(p,SYNC)) {var out=PacketByteBufs.create();out.writeBytes(DiveFrame.reset());ServerPlayNetworking.send(p,SYNC,out);}
    }
    static boolean openDeck(ServerWorld w,BlockPos start) {
        return w.isAir(start) && w.isAir(start.up()) && w.getBlockState(start.down()).isSideSolidFullSquare(w,start.down(),Direction.UP);
    }
    static boolean deck(ServerPlayerEntity p, BlockPos origin) {
        var start=origin.add(Course.START);
        if(!openDeck(p.getServer().getOverworld(),start))return false;
        p.teleport(p.getServer().getOverworld(),start.getX()+.5,start.getY(),start.getZ()+.5,Course.YAW,12);
        p.fallDistance=0;p.setVelocity(Vec3d.ZERO);p.setAir(p.getMaxAir());return true;
    }
    private static int demo(ServerPlayerEntity p) {
        Station s=Station.of(p.getServer());
        if(!ServerPlayNetworking.canSend(p,SYNC)) {message(p,"client");return 0;}
        if(s.inside(p) && s.tickets.containsKey(p.getUuid())) {message(p,"leave");return 0;}
        if(p.getWorld().getRegistryKey()!=World.OVERWORLD || p.isSpectator() || p.hasVehicle() || p.hasPassengers() ||
            !p.isOnGround() || p.isTouchingWater() || !p.getServerWorld().getBlockState(p.getBlockPos().down())
            .isSideSolidFullSquare(p.getServerWorld(),p.getBlockPos().down(),Direction.UP)) {message(p,"ground");return 0;}
        if(s.origin==null) {
            BlockPos base=new BlockPos(p.getBlockX(),250,p.getBlockZ());
            if(Course.contains(base,p.getBlockPos()) || !Course.build(p.getServerWorld(),base)) {message(p,"occupied");return 0;}
            s.origin=base;s.markDirty();message(p,"built",base.getX(),base.getZ());
        }
        if(s.inside(p)) {message(p,"ground");return 0;}
        BlockPos start=s.origin.add(Course.START);
        if(!openDeck(p.getServerWorld(),start)) {
            message(p,"changed");return 0;
        }
        stop(p);s.remember(p);deck(p,s.origin);
        ACTIVE.put(p.getUuid(),new Session(p,s.origin,ItemStack.EMPTY));
        Flashlight.equipDemo(p);
        message(p,"brief");message(p,"leave");return 1;
    }
    private static int leave(ServerPlayerEntity p) {
        Station s=Station.of(p.getServer());
        if(!s.tickets.containsKey(p.getUuid()) || !s.inside(p)) {message(p,"none");return 0;}
        if(!s.returnHome(p)) {message(p,"blocked");return 0;}
        stop(p);message(p,"home");return 1;
    }
    private static int clean(ServerPlayerEntity p) {
        Station s=Station.of(p.getServer());
        if(s.origin==null) {message(p,"none");return 0;}
        if(!s.tickets.isEmpty() || p.getServer().getPlayerManager().getPlayerList().stream().anyMatch(q ->
            q.getWorld().getRegistryKey()==World.OVERWORLD &&
            Course.contains(s.origin,new BlockPos(q.getBlockX(),s.origin.getY(),q.getBlockZ())) && q.getY()>=s.origin.getY()-29)) {
            message(p,"busy");return 0;
        }
        if(!Course.remove(p.getServer().getOverworld(),s.origin)) {message(p,"changed");return 0;}
        s.origin=null;s.markDirty();message(p,"clean");return 1;
    }
    @Override public void onInitialize() {
        KarstFeature.register();
        Cylinder.register();
        Registry.register(Registries.ITEM,id("rig"),RIG);
        Flashlight.ITEM=Registry.register(Registries.ITEM,id("flashlight"),new Flashlight());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,new Identifier("minecraft","tools_and_utilities"))).register(e->{ e.add(RIG);e.add(Flashlight.ITEM); });
        for(int i=0;i<SOUNDS.length;i++) Registry.register(Registries.SOUND_EVENT,id(SOUNDS[i]),AUDIO[i]);
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)-> dispatcher.register(
            literal("undertow")
            .then(RuleCommands.tree())
            .executes(c->{message(c.getSource().getPlayerOrThrow(),"help");return 1;})
            .then(literal("demo").requires(s->s.hasPermissionLevel(2)).executes(c->demo(c.getSource().getPlayerOrThrow())))
            .then(literal("leave").executes(c->leave(c.getSource().getPlayerOrThrow())))
            .then(literal("remove").requires(s->s.hasPermissionLevel(2)).executes(c->clean(c.getSource().getPlayerOrThrow())))
            .then(literal("kit").requires(s->s.hasPermissionLevel(2)).executes(c->{
                var p=c.getSource().getPlayerOrThrow();
                p.getInventory().offerOrDrop(new ItemStack(RIG));
                p.getInventory().offerOrDrop(new ItemStack(Cylinder.ITEM));
                p.getInventory().offerOrDrop(new ItemStack(Flashlight.ITEM));
                message(p,"kit");return 1;}))));
        // Guard the planned blocks only, including the air inside the station.
        PlayerBlockBreakEvents.BEFORE.register((w,p,pos,state,be)->{
            if(w.getRegistryKey()!=World.OVERWORLD || !(w instanceof ServerWorld sw) || pos.getY()<223 || pos.getY()>254)return true;
            return state.isOf(Cylinder.BLOCK) || !Course.reserved(Station.of(sw.getServer()).origin,pos);
        });
        UseBlockCallback.EVENT.register((p,w,hand,hit)->{
            if(w.getRegistryKey()!=World.OVERWORLD || !(w instanceof ServerWorld sw))return ActionResult.PASS;
            var pos=hit.getBlockPos();
            if(pos.getY()<222 || pos.getY()>255)return ActionResult.PASS;
            // A waterlogged cylinder restores the water source when picked up.
            var item=p.getStackInHand(hand);
            if(item.isOf(Flashlight.ITEM))return ActionResult.PASS;
            if(w.getBlockState(pos).isOf(Cylinder.BLOCK) && !(item.getItem() instanceof BucketItem)
                    && !p.isSneaking())return ActionResult.PASS;
            var o=Station.of(sw.getServer()).origin;
            if(item.isOf(Cylinder.ITEM)) {
                // Keep the two blocks needed for entry and return clear, even when nobody is on deck.
                if(o!=null && !p.isSneaking()) {
                    var target=pos.offset(hit.getSide());
                    var start=o.add(Course.START);
                    if(target.equals(start) || target.equals(start.up())) {
                        if(p instanceof ServerPlayerEntity sp)message(sp,"landing");
                        return ActionResult.FAIL;
                    }
                }
                return ActionResult.PASS;
            }
            return Course.reserved(o,pos) || Course.reserved(o,pos.offset(hit.getSide())) ? ActionResult.FAIL : ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((p,w,hand)->{
            var stack=p.getStackInHand(hand);
            if(stack.getItem() instanceof BucketItem && w instanceof ServerWorld sw && p instanceof ServerPlayerEntity sp &&
                Station.of(sw.getServer()).inside(sp))return TypedActionResult.fail(stack);
            return TypedActionResult.pass(stack);
        });
        ServerPlayNetworking.registerGlobalReceiver(CONTROL,(server,player,handler,b,response)-> {
            if(b.readableBytes()!=1) return;
            byte action=b.readByte();
            server.execute(()->{
                Session session=ACTIVE.get(player.getUuid());
                if(session!=null && session.player==player) session.control(action);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{
            Session s=ACTIVE.remove(handler.player.getUuid()); if(s!=null)s.save();
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->{
            var p=handler.player;
            var st=Station.of(server);
            if(st.tickets.containsKey(p.getUuid())) {
                if(st.inside(p)) {
                    if(!deck(p,st.origin)) {
                        message(p,st.returnHome(p)?"changed":"blocked");return;
                    }
                    ACTIVE.put(p.getUuid(),new Session(p,st.origin,ItemStack.EMPTY));message(p,"leave");
                } else st.forget(p);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var p:server.getPlayerManager().getPlayerList()) {
                Session s=ACTIVE.get(p.getUuid());
                if(s==null) continue;
                if(p!=s.player || !p.isAlive() || p.isSpectator() || !s.tick()) {
                    if(s.origin!=null) {
                        var st=Station.of(server);
                        if(st.inside(p) && p.isAlive()) st.returnHome(p);
                        else st.forget(p);
                    }
                    stop(p);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->ACTIVE.clear());
    }
}
