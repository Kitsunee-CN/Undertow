package dev.undertow;

import java.util.*;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.block.*;
import net.minecraft.registry.*;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.*;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.*;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Extends a natural pool floor after vanilla terrain, aquifers and carvers have run. */
public final class KarstFeature extends Feature<DefaultFeatureConfig> {
    public KarstFeature() {super(DefaultFeatureConfig.CODEC);}
    static void register() {
        var id=Undertow.id("karst");
        Registry.register(Registries.FEATURE,id,new KarstFeature());
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
            GenerationStep.Feature.UNDERGROUND_DECORATION,RegistryKey.of(RegistryKeys.PLACED_FEATURE,id));
    }
    @Override public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        var w=ctx.getWorld();
        if(!(w instanceof ChunkRegion) || w.toServerWorld().getRegistryKey()!=World.OVERWORLD) return false;
        return carve(w,ctx.getOrigin(),ctx.getRandom());
    }
    private static boolean natural(Block b) {
        return stone(b) || b==Blocks.SAND || b==Blocks.GRAVEL || b==Blocks.CLAY || b==Blocks.DIRT ||
            b==Blocks.MUD || b==Blocks.SANDSTONE || b==Blocks.RED_SANDSTONE || b==Blocks.RED_SAND;
    }
    private static boolean stone(Block b) {
        return b==Blocks.STONE || b==Blocks.DEEPSLATE || b==Blocks.ANDESITE || b==Blocks.DIORITE ||
            b==Blocks.GRANITE || b==Blocks.TUFF || b==Blocks.DRIPSTONE_BLOCK;
    }
    private static boolean water(BlockState s) {
        return s.isOf(Blocks.WATER) && s.getFluidState().isStill();
    }

    /** Only terrain-stage chunks are eligible. Never cut into a completed neighbor. */
    static boolean carve(StructureWorldAccess w,BlockPos origin,Random rng) {
        int cx=origin.getX()>>4,cz=origin.getZ()>>4;
        int x0=(cx<<4)+8,z0=(cz<<4)+8;
        boolean[][] allowed=new boolean[3][3];
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
            var chunk=w.getChunk(cx+i,cz+j);
            allowed[i+1][j+1]=!chunk.getStatus().isAtLeast(ChunkStatus.FULL) &&
                chunk.getStructureReferences().values().stream().allMatch(s->s.isEmpty());
        }
        return carveAllowed(w,x0,z0,rng,allowed);
    }

    static boolean carveAllowed(StructureWorldAccess w,int x0,int z0,Random rng,boolean[][] allowed) {
        if(!allowed[1][1])return false;
        // Probe below the waterline. A pair of still water blocks is required above the opening.
        int bottom=w.getBottomY()+28, top=w.getSeaLevel()-1;
        BlockPos.Mutable probe=new BlockPos.Mutable();
        for(int attempt=0;attempt<7;attempt++) {
            int x=x0+rng.nextInt(9)-4, z=z0+rng.nextInt(9)-4, wet=0;
            for(int y=top;y>=bottom;y--) {
                var state=w.getBlockState(probe.set(x,y,z));
                if(water(state)) {wet++; continue;}
                if(wet>=2 && natural(state.getBlock())) {
                    BlockPos start=new BlockPos(x,y+1,z);
                    return new Passage(w,allowed,x0,z0,rng).dig(start);
                }
                wet=0;
            }
        }
        return false;
    }
    private record Node(double x,double y,double z,double radius) {
        Node offset(double angle,double distance,double dy,double r) {
            return new Node(x+distance*Math.cos(angle),y+dy,z+distance*Math.sin(angle),r);
        }
    }
    private static final class Passage {
        private final StructureWorldAccess world;
        private final boolean[][] allowed;
        private final int x0,z0,minY;
        private final Random random;
        private final long seed;
        private final Set<BlockPos> proposed=new LinkedHashSet<>();
        Passage(StructureWorldAccess w,boolean[][] allowed,int x0,int z0,Random rng) {
            this.world=w;this.allowed=allowed;this.x0=x0;this.z0=z0;random=rng;seed=rng.nextLong();
            minY=w.getBottomY()+5;
        }
        private boolean inside(BlockPos p) {
            int x=p.getX(),z=p.getZ();
            return Math.abs(x-x0)<=21 && Math.abs(z-z0)<=21 &&
                 allowed[(x>>4)-(x0>>4)+1][(z>>4)-(z0>>4)+1] && p.getY()>minY;
        }
        private double jitter() {return random.nextDouble()*2-1;}
        private double noise(BlockPos p) {
            long n=seed ^ p.getX()*0x9E3779B97F4A7C15L ^ p.getZ()*0xC2B2AE3D27D4EB4FL ^ p.getY()*0x165667B19E3779F9L;
            n=(n^(n>>>33))*0xff51afd7ed558ccdL;
            return ((n^(n>>>33))&65535)/65536.0;
        }
        // Meandering segments, variable clearance and occasional wider chambers.
        private void tunnel(Node a,Node b) {
            double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z;
            int steps=(int)Math.ceil(2*Math.sqrt(dx*dx+dy*dy+dz*dz));
            double bend=jitter()*1.35, angle=Math.atan2(dz,dx);
            var probe=new BlockPos.Mutable();
            for(int k=0;k<=steps;k++) {
                double t=k/(double)steps,bow=Math.sin(Math.PI*t)*bend;
                double x=a.x+dx*t-bow*Math.sin(angle), z=a.z+dz*t+bow*Math.cos(angle),y=a.y+dy*t;
                double r=a.radius+(b.radius-a.radius)*t;
                int l=(int)Math.ceil(r+.23);
                for(int i=-l;i<=l;i++)for(int j=-l;j<=l;j++)for(int h=-l;h<=l;h++) {
                    probe.set(x+i+.5,y+h+.5,z+j+.5);
                    double u=probe.getX()-x,v=(probe.getY()-y)*1.11,q=probe.getZ()-z;
                    double sq=u*u+v*v+q*q;
                    if(sq>(r+.19)*(r+.19) || !inside(probe) || proposed.contains(probe))continue;
                    double rr=r+.38*(noise(probe)-.5);
                    if(sq<=rr*rr)proposed.add(probe.toImmutable());
                }
            }
        }
        private void shape(BlockPos start) {
            double angle=random.nextDouble()*Math.PI*2,side=random.nextBoolean()?1:-1;
            Node mouth=new Node(start.getX(),start.getY(),start.getZ(),1.85);
            Node bend=mouth.offset(angle,3.5+jitter(),-4.5+jitter(),1.64);
            Node fork=bend.offset(angle+side*.75,4+jitter(),-3.8+jitter(),2.4);
            tunnel(mouth,bend);tunnel(bend,fork);
            Node far=fork.offset(angle-side*.66,7+jitter()*1.7,-2.4+jitter()*1.8,1.65);
            Node chamber=far.offset(angle-side*1.87,8+jitter()*2,-2.8+jitter(),2.65);
            tunnel(fork,far);tunnel(far,chamber);
            Node back=chamber.offset(angle-side*2.7,8.5+jitter()*2,jitter()*2,1.58);
            tunnel(chamber,back);
            Node low=fork.offset(angle+side*1.53,7+jitter(),-3.8+jitter()*1.6,1.53);
            Node basin=low.offset(angle+side*2.6,8+jitter()*2,-3.4+jitter(),2.36);
            tunnel(fork,low);tunnel(low,basin);
            tunnel(basin,basin.offset(angle+side*3.76,7.2+jitter(),jitter()*3,1.55));
            if(random.nextBoolean()) tunnel(low,low.offset(angle+side*.84,6+jitter()*2,2+jitter(),1.46));
            // A loop below the first fork, or another divergent branch.
            if(random.nextInt(3)!=0) {
                Node arch=back.offset(angle+side*2.77,6+jitter()*2,-1+jitter(),1.84);
                tunnel(back,arch);tunnel(arch,basin);
            } else tunnel(back,back.offset(angle-side*1.92,7+jitter(),-1+jitter()*2,1.69));
        }
        private boolean safe(BlockPos p) {
            var now=world.getBlockState(p);
            if(water(now))return true;
            if(!natural(now.getBlock()) || !world.isValidForSetBlock(p))return false;
            for(var dir:Direction.values()) {
                var neighbor=p.offset(dir);
                var s=world.getBlockState(neighbor);
                if(water(s))continue;
                if(!s.getFluidState().isEmpty() || s.hasBlockEntity() || !s.isFullCube(world,neighbor))return false;
                if(dir==Direction.UP && s.getBlock() instanceof FallingBlock && !proposed.contains(p.up()))return false;
            }
            return true;
        }
        boolean dig(BlockPos start) {
            shape(start);
            Set<BlockPos> safe=new HashSet<>();
            for(var p:proposed) if(safe(p))safe.add(p);
            if(!safe.contains(start) || !safe.contains(start.up())) return false;
            // Keep only passages connected to the parent water body with two blocks of headroom.
            ArrayDeque<BlockPos> queue=new ArrayDeque<>();
            Set<BlockPos> feet=new LinkedHashSet<>();
            feet.add(start);queue.add(start);
            while(!queue.isEmpty()) {
                var p=queue.removeFirst();
                for(var dir:Direction.values()) {
                    var q=p.offset(dir);
                    if(safe.contains(q) && safe.contains(q.up()) && feet.add(q))queue.addLast(q);
                }
            }
            if(feet.size()<90 || feet.stream().noneMatch(p->p.getY()<=start.getY()-8))return false;
            Set<BlockPos> body=new LinkedHashSet<>(feet);
            for(var p:feet)body.add(p.up());
            int count=0;
            for(var p:body) {
                if(!water(world.getBlockState(p))) count++;
                var cap=world.getBlockState(p.up()).getBlock();
                if(cap instanceof FallingBlock && !body.contains(p.up()))return false;
            }
            if(count<130)return false;
            // Sediment in patches on the floor and subtle geological seams, no special blocks.
            Map<BlockPos,Block> lining=new LinkedHashMap<>();
            for(var p:body) {
                if(p.getY()>=start.getY()-2)continue;
                for(var dir:Direction.values()) {
                    var q=p.offset(dir);
                    if(body.contains(q) || !inside(q) || !stone(world.getBlockState(q).getBlock()))continue;
                    double n=noise(q);
                    double seam=Math.sin(q.getX()*.47+q.getZ()*.31+(seed&63)+q.getY()*.17);
                    if(dir==Direction.DOWN && seam>.14 && n<.77)lining.put(q,Blocks.CLAY);
                    else if(dir!=Direction.UP && seam<-.48 && n<.43)
                        lining.putIfAbsent(q,q.getY()<0?Blocks.TUFF:Blocks.ANDESITE);
                }
            }
            int flags=Block.NOTIFY_LISTENERS|Block.FORCE_STATE;
            for(var p:body) if(!water(world.getBlockState(p)))
                world.setBlockState(p,Blocks.WATER.getDefaultState(),flags);
            lining.forEach((p,b)->{if(world.isValidForSetBlock(p))world.setBlockState(p,b.getDefaultState(),flags);});
            return true;
        }
    }
}
