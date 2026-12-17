package dev.undertow;

import java.util.*;

/**
 * Shared flooded-cave generation. Random calls and traversal order affect the chunk seed.
 * Each invocation gets its own terrain adapter so chunk decoration may run concurrently.
 */
final class Karst {
    private Karst() {}

    enum Material { STILL_WATER, STONE, SEDIMENT, OTHER }
    enum Fill { WATER, CLAY, TUFF, ANDESITE }

    interface Terrain {
        int bottomY();
        int seaLevel();
        boolean eligible(int chunkX, int chunkZ);
        Material sample(int x, int y, int z);
        default Material sample(Pos p) { return sample(p.x,p.y,p.z); }
        boolean writable(Pos p);
        boolean falling(Pos p);
        // True for a water source or a complete, fluid-free block without a block entity.
        boolean sealed(Pos p);
        void set(Pos p, Fill fill);
        int nextInt(int bound);
        long nextLong();
        double nextDouble();
        boolean nextBoolean();
    }

    private enum Side {
        DOWN(0,-1,0), UP(0,1,0), NORTH(0,0,-1), SOUTH(0,0,1), WEST(-1,0,0), EAST(1,0,0);
        final int dx,dy,dz;
        Side(int x,int y,int z) {dx=x;dy=y;dz=z;}
    }
    private static final Side[] SIDES=Side.values();

    record Pos(int x,int y,int z) {
        Pos relative(Side dir) {return new Pos(x+dir.dx,y+dir.dy,z+dir.dz);}
        Pos above() {return new Pos(x,y+1,z);}
    }

    static boolean carve(Terrain w,int originX,int originZ) {
        int cx=originX>>4,cz=originZ>>4;
        boolean[][] allowed=new boolean[3][3];
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++)
            allowed[i+1][j+1]=w.eligible(cx+i,cz+j);
        return carveAllowed(w,(cx<<4)+8,(cz<<4)+8,allowed);
    }

    static boolean carveAllowed(Terrain w,int x0,int z0,boolean[][] allowed) {
        if(!allowed[1][1])return false;
        // Require two source blocks above a natural floor before drawing a tunnel.
        int bottom=w.bottomY()+28, top=w.seaLevel()-1;
        for(int attempt=0;attempt<7;attempt++) {
            int x=x0+w.nextInt(9)-4, z=z0+w.nextInt(9)-4, wet=0;
            for(int y=top;y>=bottom;y--) {
                var state=w.sample(x,y,z);
                if(state==Material.STILL_WATER) {wet++;continue;}
                if(wet>=2 && (state==Material.STONE || state==Material.SEDIMENT))
                    return new Passage(w,allowed,x0,z0).dig(new Pos(x,y+1,z));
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
        private final Terrain world;
        private final boolean[][] allowed;
        private final int x0,z0,minY;
        private final long seed;
        private final Set<Pos> proposed=new LinkedHashSet<>();
        Passage(Terrain w,boolean[][] allowed,int x0,int z0) {
            this.world=w;this.allowed=allowed;this.x0=x0;this.z0=z0;seed=w.nextLong();
            minY=w.bottomY()+5;
        }
        private boolean inside(Pos p) {
            int x=p.x(),z=p.z();
            return Math.abs(x-x0)<=21 && Math.abs(z-z0)<=21 &&
                 allowed[(x>>4)-(x0>>4)+1][(z>>4)-(z0>>4)+1] && p.y()>minY;
        }
        private double jitter() {return world.nextDouble()*2-1;}
        private double noise(Pos p) {
            long n=seed ^ p.x()*0x9E3779B97F4A7C15L ^ p.z()*0xC2B2AE3D27D4EB4FL ^ p.y()*0x165667B19E3779F9L;
            n=(n^(n>>>33))*0xff51afd7ed558ccdL;
            return ((n^(n>>>33))&65535)/65536.0;
        }
        // Meandering segments, variable clearance and occasional wider chambers.
        private void tunnel(Node a,Node b) {
            double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z;
            int steps=(int)Math.ceil(2*Math.sqrt(dx*dx+dy*dy+dz*dz));
            double bend=jitter()*1.35, angle=Math.atan2(dz,dx);
            for(int k=0;k<=steps;k++) {
                double t=k/(double)steps,bow=Math.sin(Math.PI*t)*bend;
                double x=a.x+dx*t-bow*Math.sin(angle), z=a.z+dz*t+bow*Math.cos(angle),y=a.y+dy*t;
                double r=a.radius+(b.radius-a.radius)*t;
                int l=(int)Math.ceil(r+.23);
                for(int i=-l;i<=l;i++)for(int j=-l;j<=l;j++)for(int h=-l;h<=l;h++) {
                    int px=(int)Math.floor(x+i+.5),py=(int)Math.floor(y+h+.5),pz=(int)Math.floor(z+j+.5);
                    double u=px-x,v=(py-y)*1.11,q=pz-z;
                    double sq=u*u+v*v+q*q;
                    if(sq>(r+.19)*(r+.19))continue;
                    Pos probe=new Pos(px,py,pz);
                    if(!inside(probe) || proposed.contains(probe))continue;
                    double rr=r+.38*(noise(probe)-.5);
                    if(sq<=rr*rr)proposed.add(probe);
                }
            }
        }
        private void shape(Pos start) {
            double angle=world.nextDouble()*Math.PI*2,side=world.nextBoolean()?1:-1;
            Node mouth=new Node(start.x(),start.y(),start.z(),1.85);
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
            if(world.nextBoolean()) tunnel(low,low.offset(angle+side*.84,6+jitter()*2,2+jitter(),1.46));
            // A loop below the first fork, or another divergent branch.
            if(world.nextInt(3)!=0) {
                Node arch=back.offset(angle+side*2.77,6+jitter()*2,-1+jitter(),1.84);
                tunnel(back,arch);tunnel(arch,basin);
            } else tunnel(back,back.offset(angle-side*1.92,7+jitter(),-1+jitter()*2,1.69));
        }

        private boolean safe(Pos p) {
            var now=world.sample(p);
            if(now==Material.STILL_WATER)return true;
            if(now==Material.OTHER || !world.writable(p))return false;
            for(var dir:SIDES) {
                var neighbor=p.relative(dir);
                if(!world.sealed(neighbor))return false;
                if(dir==Side.UP && !proposed.contains(neighbor) && world.falling(neighbor))return false;
            }
            return true;
        }
        boolean dig(Pos start) {
            shape(start);
            Set<Pos> safe=new HashSet<>();
            for(var p:proposed) if(safe(p))safe.add(p);
            if(!safe.contains(start) || !safe.contains(start.above())) return false;
            // Keep only passages connected to the parent water body with two blocks of headroom.
            ArrayDeque<Pos> queue=new ArrayDeque<>();
            Set<Pos> feet=new LinkedHashSet<>();
            feet.add(start);queue.add(start);
            while(!queue.isEmpty()) {
                var p=queue.removeFirst();
                for(var dir:SIDES) {
                    var q=p.relative(dir);
                    if(safe.contains(q) && safe.contains(q.above()) && feet.add(q))queue.addLast(q);
                }
            }
            if(feet.size()<90 || feet.stream().noneMatch(p->p.y()<=start.y()-8))return false;
            Set<Pos> body=new LinkedHashSet<>(feet);
            for(var p:feet)body.add(p.above());
            int count=0;
            for(var p:body) {
                if(world.sample(p)!=Material.STILL_WATER) count++;
                var cap=p.above();
                if(!body.contains(cap) && world.falling(cap))return false;
            }
            if(count<130)return false;
            // Sediment in patches on the floor and subtle geological seams, no special blocks.
            Map<Pos,Fill> lining=new LinkedHashMap<>();
            for(var p:body) {
                if(p.y()>=start.y()-2)continue;
                for(var dir:SIDES) {
                    var q=p.relative(dir);
                    if(body.contains(q) || !inside(q) || world.sample(q)!=Material.STONE)continue;
                    double n=noise(q);
                    double seam=Math.sin(q.x()*.47+q.z()*.31+(seed&63)+q.y()*.17);
                    if(dir==Side.DOWN && seam>.14 && n<.77)lining.put(q,Fill.CLAY);
                    else if(dir!=Side.UP && seam<-.48 && n<.43)
                        lining.putIfAbsent(q,q.y()<0?Fill.TUFF:Fill.ANDESITE);
                }
            }
            for(var p:body) if(world.sample(p)!=Material.STILL_WATER)world.set(p,Fill.WATER);
            lining.forEach((p,b)->{if(world.writable(p))world.set(p,b);});
            return true;
        }
    }
}
