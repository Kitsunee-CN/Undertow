package dev.undertow;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** A sealed dive station and submerged karst passage. All coordinates are relative to the pool lip. */
public final class Course {
    public static final BlockPos START = new BlockPos(0, 0, -3);
    public static final BlockPos GOAL = new BlockPos(-22, -21, 34);
    public static final float YAW = 0.0f;

    private Course() {}

    public static boolean contains(BlockPos origin, BlockPos pos) {
        int x = pos.getX() - origin.getX();
        int y = pos.getY() - origin.getY();
        int z = pos.getZ() - origin.getZ();
        return x >= -28 && x <= 31 && y >= -29 && y <= 7 && z >= -7 && z <= 54;
    }

    private static final class Structure {
        static final Map<BlockPos,Block> PLAN=Map.copyOf(blueprint());
    }

    static boolean reserved(BlockPos origin, BlockPos pos) {
        return origin!=null && contains(origin,pos) && Structure.PLAN.containsKey(pos.subtract(origin));
    }

    public static boolean build(ServerWorld world, BlockPos origin) {
        Box bounds = new Box(origin.add(-28,-29,-7),origin.add(32,8,55));
        if(world.getPlayers().stream().anyMatch(p->bounds.intersects(p.getBoundingBox())))return false;
        return apply(world, origin, false);
    }

    public static boolean remove(ServerWorld world, BlockPos origin) {
        return apply(world, origin, true);
    }

    private static boolean apply(ServerWorld world, BlockPos origin, boolean remove) {
        // Reserve the air inside the station too. Never overwrite an existing build or erase player edits.
        Map<BlockPos, Block> plan = Structure.PLAN;
        for (var cell : plan.entrySet()) {
            BlockPos at = origin.add(cell.getKey());
            if (!world.isInBuildLimit(at) || !world.getWorldBorder().contains(at)) return false;
            var state = world.getBlockState(at);
            if (remove && cell.getValue() != Blocks.AIR) {
                if (state != cell.getValue().getDefaultState()) return false;
            } else if (!state.isAir()) return false;
        }
        // Seal before filling. Drain before unsealing. There are no containers or ticking decorations.
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        ArrayList<BlockPos> written = new ArrayList<>(plan.size());
        for (int pass = 0; pass < 2; pass++) {
            boolean water = remove == (pass == 0);
            for (var cell : plan.entrySet()) {
                Block material = cell.getValue();
                if (material == Blocks.AIR || (material == Blocks.WATER) != water) continue;
                BlockPos local = cell.getKey();
                if (!world.setBlockState(origin.add(local), (remove ? Blocks.AIR : material).getDefaultState(), flags)) {
                    // Undo only our own writes if a world vetoes a change after the initial survey.
                    for (int i = written.size() - 1; i >= 0; i--) {
                        BlockPos p = written.get(i);
                        world.setBlockState(origin.add(p), (remove ? plan.get(p) : Blocks.AIR).getDefaultState(), flags);
                    }
                    return false;
                }
                written.add(local);
            }
        }
        return true;
    }

    private static Map<BlockPos, Block> blueprint() {
        Map<BlockPos, Block> plan = new HashMap<>();
        // x, y, z, local radius. The east gallery has a flat, two-block-high bedding plane.
        bore(plan, new double[][] {
            {0,-3,3,2.6}, {0,-5,10,2.0}, {4,-8,15,2.9}, {7,-8,16,1.4},
            {11,-8,16,1.4}, {13,-8,16,2.1}, {19,-11,20,2.3}, {23,-12,19,1.9},
            {24,-14,23,2.1}, {22,-17,30,3.2}, {21,-19,36,1.8}, {16,-18,40,2.3},
            {9,-17,40,1.8}, {4,-16,38,2.6}, {1,-17,33,1.9}, {-3,-21,33,1.7},
            {-9,-24,37,2.2}, {-17,-23,39,2.0}, {-21,-21,36,3.9}
        });
        // False leads are intentionally tempting from different directions on the return.
        bore(plan, new double[][] {
            {4,-8,15,2.2}, {1,-10,20,1.9}, {-6,-12,24,2.1}, {-10,-12,23,1.7}
        });
        bore(plan, new double[][] {
            {22,-17,30,2.2}, {17,-16,28,2.1}, {13,-15,25,1.7}, {8,-16,26,2.0}
        });
        bore(plan, new double[][] {
            {4,-16,38,2.2}, {0,-14,44,1.9}, {-3,-13,49,2.3}
        });
        for (int x = 7; x <= 11; x++) {
            for (int y = -11; y <= -5; y++) {
                for (int z = 13; z <= 18; z++) {
                    BlockPos p = new BlockPos(x,y,z);
                    if (z >= 15 && z <= 17 && y >= -9 && y <= -8) plan.put(p, Blocks.WATER);
                    else plan.remove(p);
                }
            }
        }
        // One face-sealed shell. Rock strata change with elevation and lateral folds.
        for (BlockPos p : new ArrayList<>(plan.keySet())) {
            for (Direction face : Direction.values()) {
                BlockPos wall = p.offset(face);
                if (!plan.containsKey(wall)) plan.put(wall, rock(wall));
            }
        }
        // A floor can also border water sideways, so classify sediment after constructing the shell.
        plan.replaceAll((p, b) -> {
            if (b == Blocks.WATER || plan.get(p.up()) != Blocks.WATER || plan.get(p.down()) == Blocks.WATER) return b;
            int x = p.getX(), z = p.getZ();
            if ((x >= 6 && x <= 12 && z <= 18) || Math.sin(x * .53 + z * .37) > -.15)
                return noise(x, p.getY(), z) < .3 ? Blocks.MUD : Blocks.CLAY;
            return b;
        });

        // Subtle veins break up repeated rock, with distinct visual anchors at the larger chambers.
        vein(plan, 0,-5,9, Direction.EAST, Blocks.SEA_LANTERN);
        vein(plan, 4,-8,15, Direction.UP, Blocks.CRYING_OBSIDIAN);
        vein(plan, 14,-8,17, Direction.NORTH, Blocks.CRYING_OBSIDIAN);
        vein(plan, 23,-13,21, Direction.EAST, Blocks.SHROOMLIGHT);
        vein(plan, 22,-17,30, Direction.UP, Blocks.CRYING_OBSIDIAN);
        vein(plan, 19,-19,38, Direction.SOUTH, Blocks.CRYING_OBSIDIAN);
        vein(plan, 12,-18,40, Direction.DOWN, Blocks.CRYING_OBSIDIAN);
        vein(plan, 3,-16,37, Direction.EAST, Blocks.CRYING_OBSIDIAN);
        vein(plan, -2,-20,33, Direction.NORTH, Blocks.SHROOMLIGHT);
        vein(plan, -10,-24,37, Direction.SOUTH, Blocks.CRYING_OBSIDIAN);
        vein(plan, -5,-12,23, Direction.UP, Blocks.CRYING_OBSIDIAN);
        vein(plan, 11,-15,25, Direction.UP, Blocks.CRYING_OBSIDIAN);
        vein(plan, -2,-13,48, Direction.WEST, Blocks.CRYING_OBSIDIAN);

        // A sunken survey case: amber beacon, orange stripe, dark rubber strips and a broken mast.
        for (int x = -23; x <= -21; x++) {
            for (int y = -23; y <= -21; y++) {
                BlockPos p = new BlockPos(x, y, 34);
                if (plan.containsKey(p)) plan.put(p, y == -22 ? Blocks.ORANGE_CONCRETE : Blocks.POLISHED_BLACKSTONE);
            }
        }
        plan.put(GOAL, Blocks.OCHRE_FROGLIGHT);
        plan.put(GOAL.up(), Blocks.ORANGE_STAINED_GLASS);
        plan.put(GOAL.add(1,0,0), Blocks.ORANGE_CONCRETE);
        plan.put(GOAL.add(-1,1,0), Blocks.WAXED_CUT_COPPER);
        station(plan);
        return plan;
    }

    private static void station(Map<BlockPos, Block> plan) {
        // Recessed lamps, striped toe boards and sealed bronze ribs around a rectangular moon pool.
        for (int y = -1; y <= 4; y++) {
            for (int x = -5; x <= 5; x++) {
                for (int z = -6; z <= 7; z++) {
                    int a = Math.abs(x);
                    boolean frame = a == 5 || z == -6 || z == 7;
                    boolean rib = z == -5 || z == -1 || z == 5;
                    Block b = Blocks.AIR;
                    if (y == -1) {
                        if (a <= 2 && z >= 0 && z <= 5) b = Blocks.WATER;
                        else if ((a <= 3 && (z == -1 || z == 6)) || (a == 3 && z >= 0 && z <= 5))
                            b = ((x+z) & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE;
                        else b = Blocks.DEEPSLATE_TILES;
                    } else if (frame || y == 4) {
                        b = rib ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.DEEPSLATE_BRICKS;
                        if (y == 1 && !rib) b = Blocks.WAXED_CUT_COPPER;
                        if (y == 4 && a == 2 && rib) b = Blocks.SEA_LANTERN;
                        if (y == 2 && (z == 7 || z == -6) && a == 0) b = Blocks.SEA_LANTERN;
                    } else if (a == 4 && rib) {
                        b = y == 1 ? Blocks.CYAN_CONCRETE : Blocks.POLISHED_DEEPSLATE;
                    }
                    plan.put(new BlockPos(x, y, z), b);
                }
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -1; z <= 6; z++) {
                Block b = Math.abs(x) <= 2 && z >= 0 && z <= 5 ? Blocks.WATER : Blocks.DEEPSLATE_TILES;
                plan.put(new BlockPos(x, -2, z), b);
                if (b == Blocks.WATER) plan.putIfAbsent(new BlockPos(x, -3, z), Blocks.DEEPSLATE_TILES);
            }
        }
        plan.put(new BlockPos(-3,-2,3), Blocks.SEA_LANTERN);
        plan.put(new BlockPos(3,-2,3), Blocks.SEA_LANTERN);
    }

    private static void vein(Map<BlockPos, Block> plan, int x, int y, int z, Direction direction, Block source) {
        BlockPos p = new BlockPos(x, y, z);
        while (plan.get(p) == Blocks.WATER) p = p.offset(direction);
        if (plan.containsKey(p)) plan.put(p, source);
    }

    private static Block rock(BlockPos p) {
        int x = p.getX(), y = p.getY(), z = p.getZ();
        double seam = y + Math.sin(x * .4) * .9 + Math.cos(z * .23);
        double grit = noise(x, y, z);
        if (seam > -8) return grit < .22 ? Blocks.ANDESITE : Blocks.STONE;
        if (seam > -13) return grit < .18 ? Blocks.STONE : Blocks.TUFF;
        if (seam > -20) return grit < .23 ? Blocks.TUFF : Blocks.DEEPSLATE;
        return grit < .3 ? Blocks.SMOOTH_BASALT : Blocks.DEEPSLATE;
    }

    private static double noise(int x, int y, int z) {
        int hash = x * 736373 + y * 193993 + z * 834427;
        hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
        return ((hash ^ (hash >>> 16)) & 0xffff) / 65535.0;
    }

    private static void bore(Map<BlockPos, Block> plan, double[][] nodes) {
        for (int i = 1; i < nodes.length; i++) {
            double[] a = nodes[i-1], b = nodes[i];
            double dx = b[0]-a[0], dy = b[1]-a[1], dz = b[2]-a[2];
            int steps = (int)Math.ceil(Math.sqrt(dx*dx + dy*dy + dz*dz) * 2);
            for (int k = 0; k <= steps; k++) {
                double t = (double) k / steps;
                double cx = a[0] + t*dx, cy = a[1] + t*dy, cz = a[2] + t*dz;
                double radius = a[3] + (b[3] - a[3]) * t;
                int r = (int)Math.ceil(radius + .4);
                for (int x = (int)cx-r; x <= (int)cx+r; x++) {
                    for (int z = (int)cz-r; z <= (int)cz+r; z++) {
                        for (int y = (int)cy-r; y <= Math.min(-2, (int)cy+r); y++) {
                            double u = x - cx, v = (y - cy) * 1.15, w = z - cz;
                            double edge = radius + (noise(x,y,z) - .5) * .65;
                            if (u*u + v*v + w*w <= edge*edge) plan.put(new BlockPos(x,y,z), Blocks.WATER);
                        }
                    }
                }
            }
        }
    }
}
