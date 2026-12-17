package dev.undertow;

import java.util.UUID;
import dev.undertow.Guideline.Point;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import static dev.undertow.Undertow.*;

/** Server-owned dive state. The client reports only physical controls. */
final class Session extends DiveSession {
    final ServerPlayer player;
    final ServerLevel world;
    final BlockPos origin;
    ItemStack rig;
    private UUID rigId;
    Session(ServerPlayer p, BlockPos base,ItemStack stack) {
        super(base!=null,Station.of(p.getServer()).rules);
        player=p; world=p.serverLevel();origin=base;rig=stack;reset();
        if(!stack.isEmpty()) {
            rigId=UUID.randomUUID();
            CustomData.update(DataComponents.CUSTOM_DATA,stack,n->n.putUUID("DiveId",rigId));
        }
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(!stack.isEmpty() && tag.contains("Gas")) {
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
        for(int i=0;i<inv.getContainerSize();i++) {
            ItemStack item=inv.getItem(i);
            if(matches(item)) { rig=item;return true; }
        }
        var cursor=player.containerMenu.getCarried();
        if(matches(cursor)) { rig=cursor;return true; }
        return false;
    }
    private boolean matches(ItemStack item) {
        if(!item.is(RIG)) return false;
        var tag=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.hasUUID("DiveId") && rigId.equals(tag.getUUID("DiveId"));
    }
    @Override void save() {
        if(rig.isEmpty()) return;
        CustomData.update(DataComponents.CUSTOM_DATA,rig,n->{
            n.putFloat("Gas",d.gas);n.putFloat("Main",d.broken?0:d.battery);n.putFloat("Backup",d.reserve);
            n.putInt("LampSeed",d.lampSeed);n.putInt("LampTicks",d.lampTicks);
            n.putInt("LampWarning",d.warning);n.putBoolean("LampBroken",d.broken);
        });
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
            if(world.noCollision(player,player.getBoundingBox().move(tx-player.getX(),0,tz-player.getZ())))
                player.teleportTo(tx,player.getY(),tz);
        }
    }
    @Override int seed() { return world.random.nextInt(); }
    @Override boolean activeArea() {
        return player.serverLevel()==world && (!station||Course.contains(origin,player.blockPosition()));
    }
    @Override Point eyes() { return point(player.getEyePosition()); }
    @Override boolean underwater() { return player.isUnderWater(); }
    @Override boolean creative() { return player.isCreative(); }
    @Override boolean clear(Point a,Point b) {
        var from=vector(a);
        var to=vector(b);
        return world.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,player)).getType()==HitResult.Type.MISS;
    }
    @Override void survey(Point eye) {
        BlockPos top=BlockPos.containing(vector(eye));
        int ceiling=0;
        for(int i=1;i<=24 && top.getY()+i<world.getMaxBuildHeight();i++) {
            var up=top.above(i);
            if(!world.getBlockState(up).getCollisionShape(world,up).isEmpty()) {ceiling=i;break;}
        }
        int walls=0;
        for(Direction face:Direction.Plane.HORIZONTAL) {
            BlockPos side=top.relative(face);
            if(!world.getBlockState(side).getCollisionShape(world,side).isEmpty()) walls++;
        }
        boolean soft=false;
        BlockPos feet=player.blockPosition();
        for(int i=0;i<=2;i++) {
            var f=feet.below(i);var st=world.getBlockState(f);
            if(st.getCollisionShape(world,f).isEmpty()) continue;
            Block b=st.getBlock();
            soft=player.getY()-f.getY()-1<1.45 && (b==Blocks.CLAY || b==Blocks.MUD || b==Blocks.GRAVEL ||
                 b==Blocks.SAND || b==Blocks.RED_SAND || b==Blocks.DIRT || b==Blocks.SOUL_SAND);
            break;
        }
        terrain(ceiling,walls,soft);
    }
    private static Guideline.Point point(Vec3 v) {return new Guideline.Point(v.x,v.y,v.z);}
    private static Vec3 vector(Guideline.Point p) {return new Vec3(p.x(),p.y(),p.z());}
    @Override void particles(Point p) {
        world.sendParticles(ParticleTypes.UNDERWATER,p.x(),p.y()-.26,p.z(),9,.7,.48,.7,.05);
    }
    @Override boolean atExit() {
        return player.getY()>=origin.getY()-2.1 && Math.abs(player.getX()-(origin.getX()+.5))<=4.6
            && Math.abs(player.getZ()-(origin.getZ()+.5))<=6.5;
    }
    @Override boolean refillSite() {
        return station ? player.position().distanceTo(Vec3.atBottomCenterOf(origin.offset(Course.START)))<4.5
            : world.canSeeSky(player.blockPosition().above());
    }
    @Override boolean atGoal(Point eye) {
        return vector(eye).distanceTo(Vec3.atCenterOf(origin.offset(Course.GOAL)))<3.3;
    }
    @Override boolean returnToDeck() { return deck(player,origin); }
    @Override double waterLevel(Point eye) { return station?origin.getY():eye.y()+.6; }
    @Override double currentPhase() { return world.getGameTime()*.013+Math.floor(player.getZ()/6)*.44; }
    @Override void push(double x,double z) {
        player.push(x,0,z);
        player.hurtMarked=true;
    }
    @Override void protectAir() { player.setAirSupply(player.getMaxAirSupply()); }
    @Override void drown() {
        var cause=player.damageSources().drown();
        player.getCombatTracker().recordDamage(cause,player.getHealth());
        player.setHealth(0);
        player.die(cause);
    }
    @Override void tell(String key,Object... args) { message(player,key,args); }
    @Override boolean connected() { return canSend.test(player); }
    @Override void transmit(byte[] bytes) { send.accept(player,new DivePacket(bytes)); }
}
