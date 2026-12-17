package dev.undertow;

import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Synthetic rock and aquifer fixtures, shared by the named and intermediary test runs. */
public final class KarstTest {
    private static void check(boolean ok,String detail) { if(!ok)throw new AssertionError(detail); }
    private final Map<BlockPos,Block> changes=new HashMap<>();
    private final boolean[][] allowed=new boolean[3][3];
    private final int x,z,floor;
    private Block barrier;
    private BlockPos protectedOre;
    private int waterDepth=12;
    KarstTest(int x,int z,int floor) {
        this.x=x; this.z=z; this.floor=floor;
        for(var row:allowed)Arrays.fill(row,true);
    }
    private Block read(BlockPos p) {
        if(changes.containsKey(p))return changes.get(p);
        if(p.equals(protectedOre)) return Blocks.DIAMOND_ORE;
        int y=p.getY();
        if(y>floor+waterDepth) return Blocks.AIR;
        if(y>floor) return Blocks.WATER;
        if(y==floor-2 && barrier!=null)return barrier;
        return floor<0 ? Blocks.DEEPSLATE : Blocks.STONE;
    }
    private boolean write(BlockPos p,Block b) {
        check(Math.abs(p.getX()-x)<=21 && Math.abs(p.getZ()-z)<=21 && p.getY()>-59,"Outside limits");
        check(allowed[(p.getX()>>4)-(x>>4)+1][(p.getZ()>>4)-(z>>4)+1],"Protected chunk modified");
        check(read(p)==Blocks.STONE || read(p)==Blocks.DEEPSLATE,"Protected material modified");
        check(b==Blocks.WATER || b==Blocks.CLAY || b==Blocks.ANDESITE || b==Blocks.TUFF,"Unexpected material");
        changes.put(p.immutable(),b);
        return true;
    }
    private boolean run(int seed) {
        var w=(WorldGenLevel)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{WorldGenLevel.class},(o,m,a)->switch(m.getName()){
                case "getMinBuildHeight","method_31607" -> -64;
                case "getSeaLevel","method_8615" -> 63;
                case "getBlockState","method_8320" -> read((BlockPos)a[0]).defaultBlockState();
                case "ensureCanWrite","method_37368" -> true;
                case "setBlock","method_8652","method_30092" -> write((BlockPos)a[0],((BlockState)a[1]).getBlock());
                default -> throw new UnsupportedOperationException(m.toString());
            });
        boolean hit=KarstFeature.carveAllowed(w,x,z,RandomSource.create(seed),allowed);
        check(hit==!changes.isEmpty(),"Partial write");
        if(hit) connected();
        return hit;
    }
    private void connected() {
        Set<BlockPos> unseen=new HashSet<>();
        changes.forEach((p,b)->{if(b==Blocks.WATER)unseen.add(p);});
        // Flood the new passages from all openings in the original, continuous water layer.
        ArrayDeque<BlockPos> queue=new ArrayDeque<>();
        Set<BlockPos> visited=new HashSet<>();
        for(var p:unseen)if(p.getY()==floor){queue.add(p);visited.add(p);}
        while(!queue.isEmpty()) {
            var p=queue.remove();
            unseen.remove(p);unseen.remove(p.above());
            for(var dir:Direction.values()) {
                var q=p.relative(dir);
                if(q.getY()<=floor && read(q)==Blocks.WATER && read(q.above())==Blocks.WATER && visited.add(q))
                    queue.add(q);
            }
        }
        check(unseen.isEmpty() && visited.stream().anyMatch(p->p.getY()<=floor-7),"No two-high route to water");
    }
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var a=new KarstTest(8,8,50);
        var b=new KarstTest(8,8,50);
        check(a.run(74) && b.run(74) && a.changes.equals(b.changes),"Seed repeatability");
        check(a.changes.containsValue(Blocks.CLAY) && a.changes.containsValue(Blocks.ANDESITE),"Lining");
        var ore=new KarstTest(8,8,50);
        ore.protectedOre=a.changes.entrySet().stream().filter(e->e.getValue()==Blocks.WATER &&
            e.getKey().getY()<=39).findFirst().orElseThrow().getKey();
        check(ore.run(74) && !ore.changes.containsKey(ore.protectedOre),"Ore");
        for(int depth:new int[]{0,1}) {
            var dry=new KarstTest(8,8,50);dry.waterDepth=depth;
            check(!dry.run(74),"Dry or shallow terrain");
        }
        for(Block danger:List.of(Blocks.AIR,Blocks.LAVA)) {
            var cut=new KarstTest(8,8,50); cut.barrier=danger;
            check(!cut.run(74),"Open air or lava");
        }
        var closed=new KarstTest(-8,-24,45);closed.allowed[1][1]=false;
        check(!closed.run(74),"Closed center");
        int clipped=0,full=0;
        for(int i=0;i<48;i++) {
            var open=new KarstTest(-40,-24,-18);
            if(open.run(i)) {
                full++;
                check(open.changes.containsValue(Blocks.TUFF),"Deep seam");
            }
            var edge=new KarstTest(8,8,50);
            for(var row:edge.allowed)Arrays.fill(row,false);
            edge.allowed[1][1]=true;
            if(edge.run(i))clipped++;
        }
        var other=new KarstTest(8,8,50);
        check(other.run(21) && !other.changes.equals(a.changes),"Seed variation");
        check(full>=44 && clipped>=1,"Insufficient accessible passages");
        System.out.printf("Karst checks passed. Deep %d/48, center-only %d/48, no isolated water or forbidden writes.%n",full,clipped);
    }
}
