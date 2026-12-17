package dev.undertow;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import java.util.*;

public final class CourseTest {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var method = Course.class.getDeclaredMethod("blueprint");
        method.setAccessible(true);
        Map<BlockPos, Block> grid = (Map<BlockPos, Block>)method.invoke(null);
        Map<BlockPos, Integer> distance = new HashMap<>();
        Set<BlockPos> path = new HashSet<>();
        int water=0, air=0, wet=0, silt=0, leaks=0;
        int xmin=0, xmax=0, ymin=0, ymax=0, zmin=0, zmax=0;
        for (var cell : grid.entrySet()) {
            var p = cell.getKey();
            if (!Course.contains(new BlockPos(0,0,0), p)) throw new AssertionError(p);
            xmin=Math.min(xmin,p.getX()); xmax=Math.max(xmax,p.getX());
            ymin=Math.min(ymin,p.getY()); ymax=Math.max(ymax,p.getY());
            zmin=Math.min(zmin,p.getZ()); zmax=Math.max(zmax,p.getZ());
            if (cell.getValue() == Blocks.CLAY || cell.getValue() == Blocks.MUD) silt++;
            if (cell.getValue() == Blocks.AIR) air++;
            if (cell.getValue() == Blocks.WATER) {
                water++;
                if (grid.get(p.above())==Blocks.WATER) {
                    path.add(p);
                    wet++;
                }
                for(Direction d : Direction.values()) {
                    Block b = grid.get(p.relative(d));
                    if (b == null || (b==Blocks.AIR && d!=Direction.UP)) {
                        System.out.println("Open water "+p+" "+d);
                        leaks++;
                    }
                }
            }
        }
        System.out.printf("Positions %d water %d air %d two-high water %d silt %d leaks %d x=%d..%d y=%d..%d z=%d..%d%n",
            grid.size(),water,air,wet,silt,leaks,xmin,xmax,ymin,ymax,zmin,zmax);
        ArrayDeque<BlockPos> todo=new ArrayDeque<>();
        BlockPos first=new BlockPos(0,-2,1);
        if (!path.contains(first)) throw new AssertionError("Surface not accessible");
        todo.add(first);
        distance.put(first,0);
        while(!todo.isEmpty()) {
            var p=todo.removeFirst();
            for(Direction d:Direction.values()) {
                var n=p.relative(d);
                if (path.contains(n) && distance.putIfAbsent(n,distance.get(p)+1)==null) todo.add(n);
            }
        }
        for(BlockPos target:List.of(Course.GOAL,new BlockPos(-10,-12,23),new BlockPos(8,-16,26),new BlockPos(-3,-13,49))) {
            var v=distance.entrySet().stream().filter(e->sq(e.getKey(),target)<=4).min(Map.Entry.comparingByValue());
            System.out.println(target+" nearest upright target path "+v+" reachable upright cells "+distance.size());
            if(v.isEmpty()) throw new AssertionError("Cannot reach "+target);
        }
        if(distance.size()!=wet) throw new AssertionError("Disconnected water");
        if(leaks>0) throw new AssertionError("Leaks!");
        if(grid.get(Course.START)!=Blocks.AIR || grid.get(Course.START.above())!=Blocks.AIR ||
            grid.get(Course.START.below())==Blocks.AIR) throw new AssertionError("Start!");
        if(grid.get(Course.GOAL)!=Blocks.OCHRE_FROGLIGHT) throw new AssertionError("Goal missing");
    }
    private static int sq(BlockPos a,BlockPos b){
        int x=a.getX()-b.getX(),y=a.getY()-b.getY(),z=a.getZ()-b.getZ();
        return x*x+y*y+z*z;
    }
}
