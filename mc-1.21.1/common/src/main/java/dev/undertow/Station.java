package dev.undertow;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Overworld saved data shared by all dimensions, with backward-compatible defaults. */
final class Station extends SavedData {
    // Vanilla requires a non-null data fixer. The command storage type stores arbitrary NBT.
    private static final SavedData.Factory<Station> FACTORY = new SavedData.Factory<>(
        Station::new, Station::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    final DiveRules rules=new DiveRules();
    BlockPos origin;
    record Ticket(double x, double y, double z, float yaw, float pitch) {}
    final Map<UUID, Ticket> tickets = new HashMap<>();
    static Station of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY,"undertow_station");
    }
    static Station load(CompoundTag n, HolderLookup.Provider registries) {
        Station s=new Station();
        var settings=n.getCompound("DiveRules");
        s.rules.load(key->settings.contains(key)?settings.getInt(key):-1);
        if(n.contains("station")) s.origin=BlockPos.of(n.getLong("station"));
        for(Tag el:n.getList("tickets",Tag.TAG_COMPOUND)) {
            CompoundTag t=(CompoundTag)el;
            s.tickets.put(t.getUUID("id"),new Ticket(t.getDouble("x"),t.getDouble("y"),t.getDouble("z"),t.getFloat("yaw"),t.getFloat("pitch")));
        }
        return s;
    }
    @Override public CompoundTag save(CompoundTag n, HolderLookup.Provider registries) {
        if(!rules.isDefault()){
            var settings=new CompoundTag();
            rules.save(settings::putInt);
            n.put("DiveRules",settings);
        }else n.remove("DiveRules");
        if(origin!=null) n.putLong("station",origin.asLong());
        ListTag list=new ListTag();
        tickets.forEach((id,p)->{
            CompoundTag t=new CompoundTag();
            t.putUUID("id",id); t.putDouble("x",p.x); t.putDouble("y",p.y); t.putDouble("z",p.z);
            t.putFloat("yaw",p.yaw);t.putFloat("pitch",p.pitch);list.add(t);
        });
        n.put("tickets",list);
        return n;
    }
    boolean inside(ServerPlayer p) {
        return origin!=null && p.level().dimension()==Level.OVERWORLD && Course.contains(origin,p.blockPosition());
    }
    void remember(ServerPlayer p) {
        tickets.put(p.getUUID(),new Ticket(p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot()));
        setDirty();
    }
    void forget(ServerPlayer p) {
        if(tickets.remove(p.getUUID())!=null) setDirty();
    }
    boolean returnHome(ServerPlayer p) {
        Ticket t=tickets.get(p.getUUID());
        if(t==null) return false;
        var w=p.serverLevel().getServer().overworld();
        if(!inside(p)) { forget(p); return false; }
        for(int radius=0;radius<=4;radius++) for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
          if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
          for(int offset : new int[]{0,1,-1,2,-2,3,4,5,6,7,8}) {
            double x=radius==0?t.x:Math.floor(t.x)+dx+.5, z=radius==0?t.z:Math.floor(t.z)+dz+.5;
            double y=offset==0 && radius==0?t.y:Math.floor(t.y)+offset;
            BlockPos feet=BlockPos.containing(x,y,z);
            if(!w.isInWorldBounds(feet.above()) || !w.getWorldBorder().isWithinBounds(feet)) continue;
            if(!w.getFluidState(feet).isEmpty() || !w.getFluidState(feet.above()).isEmpty()) continue;
            if(!w.noCollision(p,new AABB(x-.3,y,z-.3,x+.3,y+1.8,z+.3))) continue;
            var floor=w.getBlockState(feet.below());
            if(!floor.isFaceSturdy(w,feet.below(),Direction.UP) || floor.is(Blocks.MAGMA_BLOCK)
                || floor.is(Blocks.CACTUS) || w.getBlockState(feet).is(BlockTags.FIRE)
                || Course.contains(origin,feet))continue;
            p.teleportTo(w,x,y,z,t.yaw,t.pitch);
            p.fallDistance=0; p.setDeltaMovement(Vec3.ZERO); p.setAirSupply(p.getMaxAirSupply());forget(p);return true;
          }
        }
        return false;
    }
}
