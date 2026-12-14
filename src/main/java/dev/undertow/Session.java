package dev.undertow;

import java.util.*;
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
final class Session {
    final ServerPlayerEntity player;
    final ServerWorld world;
    final BlockPos origin;
    ItemStack rig;
    private UUID rigId;
    Guideline line;
    record Plume(Vec3d pos, int time, float size) {}
    final ArrayDeque<Plume> clouds=new ArrayDeque<>();
    Dive d;
    Vec3d last, bearing=Vec3d.ZERO;
    double surface;
    int nearest=-1, dry, cooldown, grip, age, result, sound;
    float cover, narrow, pace;
    boolean wet,contact,soft,holding,emergencyExit;
    Session(ServerPlayerEntity p, BlockPos base,ItemStack stack) {
        player=p; world=p.getServerWorld();origin=base;rig=stack;reset();
        if(!stack.isEmpty()) {
            rigId=UUID.randomUUID();
            stack.getOrCreateNbt().putUuid("DiveId",rigId);
        }
        if(!stack.isEmpty() && stack.hasNbt() && stack.getNbt().contains("Gas")) {
            d.gas=MathHelper.clamp(stack.getNbt().getFloat("Gas"),0,Dive.CAPACITY);
            d.battery=MathHelper.clamp(stack.getNbt().getFloat("Main"),0,148);
            d.reserve=MathHelper.clamp(stack.getNbt().getFloat("Backup"),0,Dive.BACKUP);
            d.broken=d.battery<=0;
            if(d.broken) d.lamp=d.reserve>0 ? 2 : 0;
        }
    }
    // The stack can be copied when a player swaps slots or moves it with the cursor.
    private boolean findRig() {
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
    boolean readyForSupply() {
        return player.getServerWorld()==world && (origin==null?findRig():Course.contains(origin,player.getBlockPos()));
    }
    void save() {
        if(rig.isEmpty()) return;
        var n=rig.getOrCreateNbt();
        n.putFloat("Gas",d.gas);n.putFloat("Main",d.broken?0:d.battery);n.putFloat("Backup",d.reserve);
    }
    private void reset() {
        d=new Dive(world.random.nextInt());
        line=new Guideline((a,b)->clear(vector(a),vector(b)));
        clouds.clear();last=null;nearest=-1;grip=0;dry=0;pace=0;sound=cooldown=0;
        wet=holding=contact=false;
    }
    void control(int cmd) {
        if(!wet) return;
        if(cmd==3) {grip=12;return;}
        if(cmd==4) {grip=0;return;}
        if(cooldown>0)return;
        if(cmd==1) d.switchLight();
        else if(cmd==2) {
            if(d.goal) {message(player,"locked");cooldown=20;return;}
            if(d.laying) d.laying=false;
            else if(!line.resume(d,point(player.getEyePos()))) {message(player,"end");cooldown=20;return;}
        } else return;
        cooldown=6; sound|=1;
    }
    boolean clear(Vec3d from,Vec3d to) {
        return world.raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,player)).getType()==HitResult.Type.MISS;
    }
    private void survey(Vec3d eye) {
        BlockPos top=BlockPos.ofFloored(eye);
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
        cover=ceiling==0?0:ceiling<=10?1:.65f;
        narrow=Math.min(1,(ceiling>0 && ceiling<=2?.52f:0)+walls*.26f);
        soft=false;
        BlockPos feet=player.getBlockPos();
        for(int i=0;i<=2;i++) {
            var f=feet.down(i);var st=world.getBlockState(f);
            if(st.getCollisionShape(world,f).isEmpty()) continue;
            Block b=st.getBlock();
            soft=player.getY()-f.getY()-1<1.45 && (b==Blocks.CLAY || b==Blocks.MUD || b==Blocks.GRAVEL ||
                 b==Blocks.SAND || b==Blocks.RED_SAND || b==Blocks.DIRT || b==Blocks.SOUL_SAND);
            break;
        }
    }
    private float silt(Vec3d eye) {
        while(!clouds.isEmpty() && d.ticks-clouds.getFirst().time>210) clouds.removeFirst();
        if(d.ticks%6==0 && soft && cover>0 && (pace>.118 || d.flow>.44f)) {
            float kick=MathHelper.clamp((pace-.105f)*6.4f+d.flow*.50f,.10f,1);
            clouds.add(new Plume(eye,d.ticks,kick));
            world.spawnParticles(ParticleTypes.UNDERWATER,eye.x,eye.y-.26,eye.z,9,.7,.48,.7,.05);
        }
        float density=0;
        for(Plume c:clouds) {
            float a=(d.ticks-c.time)/210f;
            double r=3.65+1.7*a;
            density+=c.size*.83f*Math.max(0,1-c.pos.squaredDistanceTo(eye)/(r*r))*(1-a)*(1-a);
        }
        return Math.min(1,density);
    }
    private static Guideline.Point point(Vec3d v) {return new Guideline.Point(v.x,v.y,v.z);}
    private static Vec3d vector(Guideline.Point p) {return new Vec3d(p.x(),p.y(),p.z());}
    private void reel(Vec3d eye) {
        boolean winding=d.retrieving;
        Guideline.Point here=point(eye);
        line.tick(d,here);
        if(!winding && d.retrieving) sound|=1;
        double best=1.88*1.88;nearest=-1;
        for(int i=0;i<line.size();i++) {
            Guideline.Point p=line.get(i);
            double sq=p.squaredDistanceTo(here);
            if(sq<best && clear(eye,vector(p))) {nearest=i;best=sq;}
        }
        contact=nearest>=0;
        holding=contact && grip>0;
        if(holding && d.laying) {d.laying=false;sound|=1;}
        bearing=Vec3d.ZERO;
        if(contact) {
            int i=Math.max(0,nearest-3);
            while(i<nearest && !clear(eye,vector(line.get(i))))i++;
            bearing=vector(line.get(i)).subtract(eye);
        }
    }
    private void finish() {
        message(player,"success",d.ticks/20,Math.round(d.distance),Math.round(d.gas/Dive.CAPACITY*100));
        if(!deck(player,origin)) {
            message(player,"changed");
            emergencyExit=true;
            return;
        }
        reset();result=130;
    }
    boolean tick() {
        if(emergencyExit)return false;
        age++;
        if(player.getServerWorld()!=world || (origin!=null && !Course.contains(origin,player.getBlockPos()))) return false;
        if(origin==null && !findRig()) {message(player,"lost");return false;}
        if(result>0)result--;
        if(cooldown>0)cooldown--;
        boolean wasWet=wet;wet=player.isSubmergedInWater();
        Vec3d eye=player.getEyePos();
        if(!wet) {
            d.countDown(false,player.isCreative());
            if(origin!=null && d.goal && player.getY()>=origin.getY()-2.1 &&
                Math.abs(player.getX()-(origin.getX()+.5))<=4.6 && Math.abs(player.getZ()-(origin.getZ()+.5))<=6.5) finish();
            else if(++dry>=100 && (d.ticks>0 || d.gas<Dive.CAPACITY || d.battery<148 || d.reserve<Dive.BACKUP) && ((origin==null && world.isSkyVisible(player.getBlockPos().up())) ||
                (origin!=null && player.getPos().distanceTo(Vec3d.ofBottomCenter(origin.add(Course.START)))<4.5))) {
                reset();save();message(player,"refill");
            }
            last=null;grip=0;
            if(wasWet) line.interrupt(d);
            if(wasWet || age%10==1) sync();
            if(wasWet) save();
            return true;
        }
        dry=0;
        if(last==null) {
            if(d.ticks==0) surface=origin==null ? eye.y+.6:origin.getY();
            last=eye;result=0;
        }
        if(d.ticks%4==0 || !wasWet) survey(eye);
        pace=.68f*pace+.32f*(float)Math.min(.38,eye.distanceTo(last));
        reel(eye);
        if(grip>0)grip--;
        float density=silt(eye);
        if(origin!=null && !d.goal && eye.distanceTo(Vec3d.ofCenter(origin.add(Course.GOAL)))<3.3) {
            d.goal=true;d.laying=false;d.fault();sound|=1;message(player,"found");
        }
        d.step(pace,(float)(surface-eye.y),cover,narrow,density,contact,holding);
        if(d.warning==65)sound|=2;
        if(d.surge==102)sound|=4;
        if(d.flow>.09 && age%4==0) {
            double scale=(holding?.008:.042)*d.flow;
            double phase=world.getTime()*.013+Math.floor(player.getZ()/6)*.44;
            player.addVelocity(scale*Math.cos(phase),0,scale*Math.sin(phase));
            player.velocityModified=true;
        }
        // Keep vanilla air damage from shortening the exact grace period.
        player.setAir(player.getMaxAir());
        int was=d.breathless;
        if(d.countDown(true,player.isCreative())) {
            save();
            // A timed death must not turn into a generic /kill or a return to the demo deck.
            var cause=player.getDamageSources().drown();
            player.getDamageTracker().onDamage(cause,player.getHealth());
            player.setHealth(0);
            player.onDeath(cause);
            return false;
        }
        if(d.ticks%10==0 || d.breathless==0)save();
        if(age%3==0 || !wasWet || sound!=0 || (was>=0)!=(d.breathless>=0)
                || (d.breathless>=0 && d.breathless%20==0))sync();
        last=eye;
        return true;
    }
    void sync() {
        if(!ServerPlayNetworking.canSend(player,SYNC))return;
        var b=PacketByteBufs.create();b.writeBoolean(true);b.writeBoolean(wet);b.writeBoolean(origin!=null);b.writeInt(result);b.writeShort(d.breathless);
        b.writeFloat(d.gas/Dive.CAPACITY);b.writeFloat(d.depth);b.writeFloat(d.stress);b.writeFloat(d.silt);
        b.writeFloat(d.light);b.writeFloat(d.visibility);b.writeFloat(d.roof);b.writeFloat(d.flow);b.writeFloat(d.lineUsed);
        b.writeFloat(d.reserve/Dive.BACKUP);b.writeInt(d.ticks);b.writeByte(d.lamp);b.writeByte(d.warning);
        b.writeBoolean(d.laying);b.writeBoolean(contact);b.writeBoolean(holding);b.writeBoolean(d.goal);b.writeByte(sound|(d.retrieving?8:0));
        sound=0;
        put(b,bearing);
        // Only nearby segments are transmitted, with an index so distant gaps are never bridged.
        int countAt=b.writerIndex();b.writeShort(0);int count=0;
        Guideline.Point eye=point(player.getEyePos());
        if(wet) for(int i=0;i<line.size();i++) {
            if(eye.squaredDistanceTo(line.get(i))>18*18)continue;
            count++;b.writeShort(i);put(b,vector(line.get(i)));
        }
        b.setShort(countAt,count);ServerPlayNetworking.send(player,SYNC,b);
    }
    static void put(net.minecraft.network.PacketByteBuf b,Vec3d v) {
        b.writeDouble(v.x);b.writeDouble(v.y);b.writeDouble(v.z);
    }
}
