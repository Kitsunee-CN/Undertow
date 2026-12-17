package dev.undertow;

import net.minecraft.world.entity.Pose;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Test the swimming pose so a diver crawling slowly still has the normal risk. */
final class Passage {
    static Snag.Sample sample(ServerPlayer p) {
        if(p.isCreative() || p.isSpectator() || p.isPassenger() || !p.isUnderWater())return Snag.Sample.EXEMPT;
        if(p.getPose()!=Pose.SWIMMING)return Snag.Sample.OPEN;
        var body=p.getBoundingBox();
        return Snag.Section.measure(p.getX(),p.getZ(),body.minY,body.maxY,p.isSprinting(),(out,x0,y0,z0,x1,y1,z1)->{
            var area=new AABB(x0,y0,z0,x1,y1,z1);
            for(var shape:p.serverLevel().getBlockCollisions(p,area))shape.forAllBoxes(out::box);
        });
    }
}
