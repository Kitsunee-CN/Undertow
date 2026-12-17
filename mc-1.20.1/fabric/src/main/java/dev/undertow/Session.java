package dev.undertow;

import java.util.UUID;
import dev.undertow.Guideline.Point;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.block.*;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

import static dev.undertow.Undertow.*;

/** Server-owned dive state. The client reports only physical controls. */
final class Session extends DiveSession {
    final ServerPlayerEntity player;
    final ServerWorld world;
    final BlockPos origin;
    ItemStack rig;
    private UUID rigId;
    Session(ServerPlayerEntity p, BlockPos base,ItemStack stack) {
        super(base!=null,Station.of(p.getServer()).rules);
        player=p; world=p.getServerWorld();origin=base;rig=stack;reset();
        if(!stack.isEmpty()) {
            rigId=UUID.randomUUID();
            stack.getOrCreateNbt().putUuid("DiveId",rigId);
        }
        var tag=stack.getNbt();
        if(!stack.isEmpty() && tag!=null && tag.contains("Gas")) {
            restore(tag.getFloat("Gas"),tag.getFloat("Main"),tag.getFloat("Backup"));
            if(tag.contains("LampSeed")){
                d.broken=tag.getBoolean("LampBroken");
                d.restoreLamp(tag.getInt("LampSeed"),tag.getInt("LampTicks"),tag.getInt("LampWarning"));
            }
        }
    }
    // The stack can be copied when a player swaps slots or moves it with the cursor.
    @Override boolean findRig() {
        var inv=player.getInventory();
        for(int i=0;i<inv.size();i++) {
            ItemStack item=inv.getStack(i);
            if(matches(item)) { rig=item;return true; }
        }
        var cursor=player.currentScreenHandler.getCursorStack();
        if(matches(cursor)) { rig=cursor;return true; }
        return false;
    }
    private boolean matches(ItemStack item) {
        return item.isOf(RIG) && item.hasNbt() && item.getNbt().containsUuid("DiveId") &&
            rigId.equals(item.getNbt().getUuid("DiveId"));
    }
    @Override void save() {
        if(rig.isEmpty()) return;
        var n=rig.getOrCreateNbt();
        n.putFloat("Gas",d.gas);n.putFloat("Main",d.broken?0:d.battery);n.putFloat("Backup",d.reserve);
            n.putInt("LampSeed",d.lampSeed);n.putInt("LampTicks",d.lampTicks);
            n.putInt("LampWarning",d.warning);n.putBoolean("LampBroken",d.broken);
    }
    @Override Snag.Sample passage(){return Passage.sample(player);}
    @Override int flashlight(){return Flashlight.tick(player);}
    @Override void constrain(Point eye){
        // Client prediction handles normal movement. Correct only drift beyond the anchor tolerance.
        double x=eye.x()-snag.anchor().x(), z=eye.z()-snag.anchor().z();
        double advance=x*snag.dx()+z*snag.dz(), side=x*snag.dz()-z*snag.dx();
        if(advance>.18 || Math.abs(side)>.32){
            double back=Math.min(0,advance);
            double tx=snag.anchor().x()+snag.dx()*back, tz=snag.anchor().z()+snag.dz()*back;
            if(world.isSpaceEmpty(player,player.getBoundingBox().offset(tx-player.getX(),0,tz-player.getZ())))
                player.requestTeleport(tx,player.getY(),tz);
        }
    }
    @Override int seed() { return world.random.nextInt(); }
    @Override boolean activeArea() {
        return player.getServerWorld()==world && (!station||Course.contains(origin,player.getBlockPos()));
    }
    @Override Point eyes() { return point(player.getEyePos()); }
    @Override boolean underwater() { return player.isSubmergedInWater(); }
    @Override boolean creative() { return player.isCreative(); }
    @Override boolean clear(Point a,Point b) {
        var from=vector(a);
        var to=vector(b);
        return world.raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,player)).getType()==HitResult.Type.MISS;
    }
    @Override void survey(Point eye) {
        BlockPos top=BlockPos.ofFloored(vector(eye));
        int ceiling=0;
        for(int i=1;i<=24 && top.getY()+i<world.getTopY();i++) {
            var up=top.up(i);
            if(!world.getBlockState(up).getCollisionShape(world,up).isEmpty()) {ceiling=i;break;}
        }
        int walls=0;
        for(Direction face:Direction.Type.HORIZONTAL) {
            BlockPos side=top.offset(face);
            if(!world.getBlockState(side).getCollisionShape(world,side).isEmpty()) walls++;
        }
        boolean soft=false;
        BlockPos feet=player.getBlockPos();
        for(int i=0;i<=2;i++) {
            var f=feet.down(i);var st=world.getBlockState(f);
            if(st.getCollisionShape(world,f).isEmpty()) continue;
            Block b=st.getBlock();
            soft=player.getY()-f.getY()-1<1.45 && (b==Blocks.CLAY || b==Blocks.MUD || b==Blocks.GRAVEL ||
                 b==Blocks.SAND || b==Blocks.RED_SAND || b==Blocks.DIRT || b==Blocks.SOUL_SAND);
            break;
        }
        terrain(ceiling,walls,soft);
    }
    private static Guideline.Point point(Vec3d v) {return new Guideline.Point(v.x,v.y,v.z);}
    private static Vec3d vector(Guideline.Point p) {return new Vec3d(p.x(),p.y(),p.z());}
    @Override void particles(Point p) {
        world.spawnParticles(ParticleTypes.UNDERWATER,p.x(),p.y()-.26,p.z(),9,.7,.48,.7,.05);
    }
    @Override boolean atExit() {
        return player.getY()>=origin.getY()-2.1 && Math.abs(player.getX()-(origin.getX()+.5))<=4.6
            && Math.abs(player.getZ()-(origin.getZ()+.5))<=6.5;
    }
    @Override boolean refillSite() {
        return station ? player.getPos().distanceTo(Vec3d.ofBottomCenter(origin.add(Course.START)))<4.5
            : world.isSkyVisible(player.getBlockPos().up());
    }
    @Override boolean atGoal(Point eye) {
        return vector(eye).distanceTo(Vec3d.ofCenter(origin.add(Course.GOAL)))<3.3;
    }
    @Override boolean returnToDeck() { return deck(player,origin); }
    @Override double waterLevel(Point eye) { return station?origin.getY():eye.y()+.6; }
    @Override double currentPhase() { return world.getTime()*.013+Math.floor(player.getZ()/6)*.44; }
    @Override void push(double x,double z) {
        player.addVelocity(x,0,z);
        player.velocityModified=true;
    }
    @Override void protectAir() { player.setAir(player.getMaxAir()); }
    @Override void drown() {
        var cause=player.getDamageSources().drown();
        player.getDamageTracker().onDamage(cause,player.getHealth());
        player.setHealth(0);
        player.onDeath(cause);
    }
    @Override void tell(String key,Object... args) { message(player,key,args); }
    @Override boolean connected() { return ServerPlayNetworking.canSend(player,SYNC); }
    @Override void transmit(byte[] bytes) {
        var buf=PacketByteBufs.create();
        buf.writeBytes(bytes);
        ServerPlayNetworking.send(player,SYNC,buf);
    }
}
