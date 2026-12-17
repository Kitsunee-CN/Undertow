package dev.undertow;

import net.minecraft.entity.EntityPose;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;

/** Test the swimming pose so a diver crawling slowly still has the normal risk. */
final class Passage {
    static Snag.Sample sample(ServerPlayerEntity p) {
        if(p.isCreative() || p.isSpectator() || p.hasVehicle() || !p.isSubmergedInWater())return Snag.Sample.EXEMPT;
        if(p.getPose()!=EntityPose.SWIMMING)return Snag.Sample.OPEN;
        var body=p.getBoundingBox();
        return Snag.Section.measure(p.getX(),p.getZ(),body.minY,body.maxY,p.isSprinting(),(out,x0,y0,z0,x1,y1,z1)->{
            var area=new Box(x0,y0,z0,x1,y1,z1);
            for(var shape:p.getServerWorld().getBlockCollisions(p,area))shape.forEachBox(out::box);
        });
    }
}
