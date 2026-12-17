package dev.undertow;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.*;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

/** Overworld saved data shared by all dimensions, with backward-compatible defaults. */
final class Station extends PersistentState {
    final DiveRules rules=new DiveRules();
    BlockPos origin;
    record Ticket(double x, double y, double z, float yaw, float pitch) {}
    final Map<UUID, Ticket> tickets = new HashMap<>();
    static Station of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(Station::load,Station::new,"undertow_station");
    }
    static Station load(NbtCompound n) {
        Station s=new Station();
        var settings=n.getCompound("DiveRules");
        s.rules.load(key->settings.contains(key)?settings.getInt(key):-1);
        if(n.contains("station")) s.origin=BlockPos.fromLong(n.getLong("station"));
        for(NbtElement el:n.getList("tickets",NbtElement.COMPOUND_TYPE)) {
            NbtCompound t=(NbtCompound)el;
            s.tickets.put(t.getUuid("id"),new Ticket(t.getDouble("x"),t.getDouble("y"),t.getDouble("z"),t.getFloat("yaw"),t.getFloat("pitch")));
        }
        return s;
    }
    @Override public NbtCompound writeNbt(NbtCompound n) {
        if(!rules.isDefault()){
            var settings=new NbtCompound();
            rules.save(settings::putInt);
            n.put("DiveRules",settings);
        }else n.remove("DiveRules");
        if(origin!=null) n.putLong("station",origin.asLong());
        NbtList list=new NbtList();
        tickets.forEach((id,p)->{
            NbtCompound t=new NbtCompound();
            t.putUuid("id",id); t.putDouble("x",p.x); t.putDouble("y",p.y); t.putDouble("z",p.z);
            t.putFloat("yaw",p.yaw);t.putFloat("pitch",p.pitch);list.add(t);
        });
        n.put("tickets",list);
        return n;
    }
    boolean inside(ServerPlayerEntity p) {
        return origin!=null && p.getWorld().getRegistryKey()==World.OVERWORLD && Course.contains(origin,p.getBlockPos());
    }
    void remember(ServerPlayerEntity p) {
        tickets.put(p.getUuid(),new Ticket(p.getX(),p.getY(),p.getZ(),p.getYaw(),p.getPitch()));
        markDirty();
    }
    void forget(ServerPlayerEntity p) {
        if(tickets.remove(p.getUuid())!=null) markDirty();
    }
    boolean returnHome(ServerPlayerEntity p) {
        Ticket t=tickets.get(p.getUuid());
        if(t==null) return false;
        var w=p.getServer().getOverworld();
        if(!inside(p)) { forget(p); return false; }
        for(int radius=0;radius<=4;radius++) for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
          if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
          for(int offset : new int[]{0,1,-1,2,-2,3,4,5,6,7,8}) {
            double x=radius==0?t.x:Math.floor(t.x)+dx+.5, z=radius==0?t.z:Math.floor(t.z)+dz+.5;
            double y=offset==0 && radius==0?t.y:Math.floor(t.y)+offset;
            BlockPos feet=BlockPos.ofFloored(x,y,z);
            if(!w.isInBuildLimit(feet.up()) || !w.getWorldBorder().contains(feet)) continue;
            if(!w.getFluidState(feet).isEmpty() || !w.getFluidState(feet.up()).isEmpty()) continue;
            if(!w.isSpaceEmpty(p,new Box(x-.3,y,z-.3,x+.3,y+1.8,z+.3))) continue;
            var floor=w.getBlockState(feet.down());
            if(!floor.isSideSolidFullSquare(w,feet.down(),Direction.UP) || floor.isOf(net.minecraft.block.Blocks.MAGMA_BLOCK)
                || floor.isOf(net.minecraft.block.Blocks.CACTUS) || w.getBlockState(feet).isIn(net.minecraft.registry.tag.BlockTags.FIRE)
                || Course.contains(origin,feet))continue;
            p.teleport(w,x,y,z,t.yaw,t.pitch);
            p.fallDistance=0; p.setVelocity(Vec3d.ZERO); p.setAir(p.getMaxAir());forget(p);return true;
          }
        }
        return false;
    }
}
