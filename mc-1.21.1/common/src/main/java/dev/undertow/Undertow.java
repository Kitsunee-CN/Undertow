package dev.undertow;

import com.mojang.brigadier.CommandDispatcher;
import java.util.*;
import java.util.function.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import static net.minecraft.commands.Commands.literal;

public final class Undertow {
    public static ResourceLocation id(String path) {return ResourceLocation.fromNamespaceAndPath("undertow",path);}
    public static final ResourceLocation SYNC=id("dive_v3"), CONTROL=id("controls_v3");
    public static final String[] SOUNDS=DiveFrame.SOUNDS;
    public static final SoundEvent[] AUDIO=Arrays.stream(SOUNDS).map(n->SoundEvent.createVariableRangeEvent(id(n))).toArray(SoundEvent[]::new);
    private static final Map<UUID,Session> ACTIVE=new HashMap<>();
    static void message(ServerPlayer p,String key,Object... args) {
        p.sendSystemMessage(Component.translatable("undertow."+key,args).withStyle(ChatFormatting.AQUA));
    }
    static Predicate<ServerPlayer> canSend;
    static BiConsumer<ServerPlayer,DivePacket> send;
    static final ResourceKey<CreativeModeTab> TOOLS=ResourceKey.create(Registries.CREATIVE_MODE_TAB,
        ResourceLocation.withDefaultNamespace("tools_and_utilities"));
    public static Item RIG;
    static Item createRig() { return new Item(new Item.Properties().stacksTo(1)) {
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player u,InteractionHand h) {
            ItemStack stack=u.getItemInHand(h);
            if(u instanceof ServerPlayer p) {
                if(p.isUnderWater() || p.isSpectator()) message(p,"dry");
                else if(ACTIVE.containsKey(p.getUUID())) {
                    if(ACTIVE.get(p.getUUID()).origin==null) {stop(p);message(p,"off");}
                    else message(p,"leave");
                } else if(canSend.test(p)) {
                    ACTIVE.put(p.getUUID(),new Session(p,null,stack));message(p,"ready");
                } else message(p,"client");
                u.getCooldowns().addCooldown(this,12);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }; }
    static float supply(ServerPlayer p,float available) {
        Session s=ACTIVE.get(p.getUUID());
        if(s==null || s.player!=p || !p.isAlive() || p.isSpectator() || !s.readyForSupply()) {
            message(p,"cylinder.disconnected");
            return 0;
        }
        float taken=s.d.takeGas(available);
        if(taken<=0) {message(p,"cylinder.full");return 0;}
        p.setAirSupply(p.getMaxAirSupply());
        s.save();
        s.sound|=1;
        s.sync();
        message(p,"cylinder.supplied",Mth.ceil(s.d.gas*100/Dive.CAPACITY),
            Mth.ceil((available-taken)*100/Cylinder.CAPACITY));
        return taken;
    }
    private static void stop(ServerPlayer p) {
        var session=ACTIVE.remove(p.getUUID());
        if(session!=null) session.save();
        if(canSend.test(p)) send.accept(p,new DivePacket(DiveFrame.reset()));
    }
    static boolean openDeck(ServerLevel w,BlockPos start) {
        return w.isEmptyBlock(start) && w.isEmptyBlock(start.above()) && w.getBlockState(start.below()).isFaceSturdy(w,start.below(),Direction.UP);
    }
    static boolean deck(ServerPlayer p, BlockPos origin) {
        var start=origin.offset(Course.START);
        if(!openDeck(p.getServer().overworld(),start))return false;
        p.teleportTo(p.getServer().overworld(),start.getX()+.5,start.getY(),start.getZ()+.5,Course.YAW,12);
        p.fallDistance=0;p.setDeltaMovement(Vec3.ZERO);p.setAirSupply(p.getMaxAirSupply());return true;
    }
    private static int demo(ServerPlayer p) {
        Station s=Station.of(p.getServer());
        if(!canSend.test(p)) {message(p,"client");return 0;}
        if(s.inside(p) && s.tickets.containsKey(p.getUUID())) {message(p,"leave");return 0;}
        if(p.level().dimension()!=Level.OVERWORLD || p.isSpectator() || p.isPassenger() || p.isVehicle() ||
            !p.onGround() || p.isInWater() || !p.serverLevel().getBlockState(p.blockPosition().below())
            .isFaceSturdy(p.serverLevel(),p.blockPosition().below(),Direction.UP)) {message(p,"ground");return 0;}
        if(s.origin==null) {
            BlockPos base=new BlockPos(p.getBlockX(),250,p.getBlockZ());
            if(Course.contains(base,p.blockPosition()) || !Course.build(p.serverLevel(),base)) {message(p,"occupied");return 0;}
            s.origin=base;s.setDirty();message(p,"built",base.getX(),base.getZ());
        }
        if(s.inside(p)) {message(p,"ground");return 0;}
        BlockPos start=s.origin.offset(Course.START);
        if(!openDeck(p.serverLevel(),start)) {
            message(p,"changed");return 0;
        }
        stop(p);s.remember(p);deck(p,s.origin);
        ACTIVE.put(p.getUUID(),new Session(p,s.origin,ItemStack.EMPTY));
        Flashlight.equipDemo(p);
        message(p,"brief");message(p,"leave");return 1;
    }
    private static int leave(ServerPlayer p) {
        Station s=Station.of(p.getServer());
        if(!s.tickets.containsKey(p.getUUID()) || !s.inside(p)) {message(p,"none");return 0;}
        if(!s.returnHome(p)) {message(p,"blocked");return 0;}
        stop(p);message(p,"home");return 1;
    }
    private static int clean(ServerPlayer p) {
        Station s=Station.of(p.getServer());
        if(s.origin==null) {message(p,"none");return 0;}
        if(!s.tickets.isEmpty() || p.getServer().getPlayerList().getPlayers().stream().anyMatch(q ->
            q.level().dimension()==Level.OVERWORLD &&
            Course.contains(s.origin,new BlockPos(q.getBlockX(),s.origin.getY(),q.getBlockZ())) && q.getY()>=s.origin.getY()-29)) {
            message(p,"busy");return 0;
        }
        if(!Course.remove(p.getServer().overworld(),s.origin)) {message(p,"changed");return 0;}
        s.origin=null;s.setDirty();message(p,"clean");return 1;
    }
    static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            literal("undertow")
            .then(RuleCommands.tree())
            .executes(c->{message(c.getSource().getPlayerOrException(),"help");return 1;})
            .then(literal("demo").requires(s->s.hasPermission(2)).executes(c->demo(c.getSource().getPlayerOrException())))
            .then(literal("leave").executes(c->leave(c.getSource().getPlayerOrException())))
            .then(literal("remove").requires(s->s.hasPermission(2)).executes(c->clean(c.getSource().getPlayerOrException())))
            .then(literal("kit").requires(s->s.hasPermission(2)).executes(c->{
                var p=c.getSource().getPlayerOrException();
                p.getInventory().placeItemBackInInventory(new ItemStack(RIG));
                p.getInventory().placeItemBackInInventory(new ItemStack(Cylinder.ITEM));
                p.getInventory().placeItemBackInInventory(new ItemStack(Flashlight.ITEM));
                message(p,"kit");return 1;})));
    }
    // Guard the planned blocks only, including the air inside the station.
    static boolean allowBreak(Level w,BlockPos pos,BlockState state) {
        if(w.dimension()!=Level.OVERWORLD || !(w instanceof ServerLevel sw) || pos.getY()<223 || pos.getY()>254)return true;
        return state.is(Cylinder.BLOCK) || !Course.reserved(Station.of(sw.getServer()).origin,pos);
    }
    static InteractionResult useBlock(Player p,Level w,InteractionHand hand,BlockHitResult hit) {
        if(w.dimension()!=Level.OVERWORLD || !(w instanceof ServerLevel sw))return InteractionResult.PASS;
        var pos=hit.getBlockPos();
        if(pos.getY()<222 || pos.getY()>255)return InteractionResult.PASS;
        // A waterlogged cylinder restores the water source when picked up.
        var item=p.getItemInHand(hand);
        if(item.is(Flashlight.ITEM))return InteractionResult.PASS;
        if(w.getBlockState(pos).is(Cylinder.BLOCK) && !(item.getItem() instanceof BucketItem)
                && !p.isShiftKeyDown())return InteractionResult.PASS;
        var o=Station.of(sw.getServer()).origin;
        if(item.is(Cylinder.ITEM)) {
            // Keep the two blocks needed for entry and return clear, even when nobody is on deck.
            if(o!=null && !p.isShiftKeyDown()) {
                var target=pos.relative(hit.getDirection());
                var start=o.offset(Course.START);
                if(target.equals(start) || target.equals(start.above())) {
                    if(p instanceof ServerPlayer sp)message(sp,"landing");
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.PASS;
        }
        return Course.reserved(o,pos) || Course.reserved(o,pos.relative(hit.getDirection())) ? InteractionResult.FAIL : InteractionResult.PASS;
    }
    static boolean blockBucket(Player p,Level w,InteractionHand hand) {
        return p.getItemInHand(hand).getItem() instanceof BucketItem && w instanceof ServerLevel sw
            && p instanceof ServerPlayer sp && Station.of(sw.getServer()).inside(sp);
    }
    static void control(ServerPlayer p, Controls packet) {
        Session session=ACTIVE.get(p.getUUID());
        if(session!=null && session.player==p) session.control(packet.action());
    }
    static void disconnect(ServerPlayer p) {
        Session s=ACTIVE.remove(p.getUUID());
        if(s!=null)s.save();
    }
    static void join(ServerPlayer p) {
        var server=p.serverLevel().getServer();
        var st=Station.of(server);
        if(st.tickets.containsKey(p.getUUID())) {
            if(st.inside(p)) {
                if(!deck(p,st.origin)) {
                    message(p,st.returnHome(p)?"changed":"blocked");return;
                }
                ACTIVE.put(p.getUUID(),new Session(p,st.origin,ItemStack.EMPTY));message(p,"leave");
            } else st.forget(p);
        }
    }
    static void tick(MinecraftServer server) {
        for(var p:server.getPlayerList().getPlayers()) {
            Session s=ACTIVE.get(p.getUUID());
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
    }
    static void stopped() {ACTIVE.clear();}
}
