package dev.undertow;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;

/** Shared station, submerged passage and reversible installation. Coordinates are relative to the pool lip. */
final class CourseLayout {
    private CourseLayout() {}

    static final Pos START = new Pos(0, 0, -3);
    static final Pos GOAL = new Pos(-22, -21, 34);
    static final float YAW = 0.0f;
    static final Pos MIN = new Pos(-28, -29, -7);
    static final Pos LIMIT = new Pos(32, 8, 55);

    static boolean contains(int x, int y, int z) {
        return x >= MIN.x && x < LIMIT.x && y >= MIN.y && y < LIMIT.y && z >= MIN.z && z < LIMIT.z;
    }

    record Pos(int x, int y, int z) {
        Pos add(int dx, int dy, int dz) { return new Pos(x + dx, y + dy, z + dz); }
        Pos offset(Face face) { return add(face.dx, face.dy, face.dz); }
        Pos up() { return add(0, 1, 0); }
        Pos down() { return add(0, -1, 0); }
    }

    private enum Face {
        DOWN(0,-1,0), UP(0,1,0), NORTH(0,0,-1), SOUTH(0,0,1), WEST(-1,0,0), EAST(1,0,0);
        final int dx, dy, dz;
        Face(int dx, int dy, int dz) { this.dx = dx; this.dy = dy; this.dz = dz; }
    }

    // Each name corresponds to a vanilla block path shared by all supported versions.
    private enum Material {
        AIR, ANDESITE, BLACK_CONCRETE, CLAY, CRYING_OBSIDIAN, CYAN_CONCRETE, DEEPSLATE,
        DEEPSLATE_BRICKS, DEEPSLATE_TILES, MUD, OCHRE_FROGLIGHT, ORANGE_CONCRETE,
        ORANGE_STAINED_GLASS, POLISHED_BLACKSTONE, POLISHED_DEEPSLATE, SEA_LANTERN, SHROOMLIGHT,
        SMOOTH_BASALT, STONE, TUFF, WATER, WAXED_CUT_COPPER, WAXED_OXIDIZED_CUT_COPPER,
        YELLOW_CONCRETE
    }

    static <P,B> Map<P,B> blueprint(Function<Pos,P> position, Function<String,B> block) {
        var palette = new EnumMap<Material,B>(Material.class);
        for (Material material : Material.values())
            palette.put(material, block.apply(material.name().toLowerCase(Locale.ROOT)));
        var plan = new HashMap<P,B>();
        layout().forEach((cell, material) -> plan.put(position.apply(cell), palette.get(material)));
        return plan;
    }

    static <P,B> boolean apply(Map<P,B> plan, B air, B water, boolean remove,
                                 BiPredicate<P,B> matches, BiPredicate<P,B> write) {
        // Reserve the air inside the station too. Never overwrite a build or erase player edits.
        for (var cell : plan.entrySet()) {
            if (!matches.test(cell.getKey(), remove ? cell.getValue() : air)) return false;
        }
        // Seal before filling. Drain before unsealing.
        var written = new ArrayList<P>(plan.size());
        for (int pass = 0; pass < 2; pass++) {
            boolean waterPass = remove == (pass == 0);
            for (var cell : plan.entrySet()) {
                B material = cell.getValue();
                if (material == air || (material == water) != waterPass) continue;
                P local = cell.getKey();
                if (!write.test(local, remove ? air : material)) {
                    // Undo only our own writes if a world vetoes a change after the initial survey.
                    for (int i = written.size() - 1; i >= 0; i--) {
                        P p = written.get(i);
                        write.test(p, remove ? plan.get(p) : air);
                    }
                    return false;
                }
                written.add(local);
            }
        }
        return true;
    }

    private static Map<Pos, Material> layout() {
        Map<Pos, Material> plan = new HashMap<>();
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
                    Pos p = new Pos(x,y,z);
                    if (z >= 15 && z <= 17 && y >= -9 && y <= -8) plan.put(p, Material.WATER);
                    else plan.remove(p);
                }
            }
        }
        // One face-sealed shell. Rock strata change with elevation and lateral folds.
        Face[] faces = Face.values();
        for (Pos p : new ArrayList<>(plan.keySet())) {
            for (Face face : faces) {
                Pos wall = p.offset(face);
                if (!plan.containsKey(wall)) plan.put(wall, rock(wall));
            }
        }
        // A floor can also border water sideways, so classify sediment after constructing the shell.
        plan.replaceAll((p, b) -> {
            if (b == Material.WATER || plan.get(p.up()) != Material.WATER || plan.get(p.down()) == Material.WATER) return b;
            int x = p.x, z = p.z;
            if ((x >= 6 && x <= 12 && z <= 18) || Math.sin(x * .53 + z * .37) > -.15)
                return noise(x, p.y, z) < .3 ? Material.MUD : Material.CLAY;
            return b;
        });

        // Subtle veins break up repeated rock, with distinct visual anchors at the larger chambers.
        vein(plan, 0,-5,9, Face.EAST, Material.SEA_LANTERN);
        vein(plan, 4,-8,15, Face.UP, Material.CRYING_OBSIDIAN);
        vein(plan, 14,-8,17, Face.NORTH, Material.CRYING_OBSIDIAN);
        vein(plan, 23,-13,21, Face.EAST, Material.SHROOMLIGHT);
        vein(plan, 22,-17,30, Face.UP, Material.CRYING_OBSIDIAN);
        vein(plan, 19,-19,38, Face.SOUTH, Material.CRYING_OBSIDIAN);
        vein(plan, 12,-18,40, Face.DOWN, Material.CRYING_OBSIDIAN);
        vein(plan, 3,-16,37, Face.EAST, Material.CRYING_OBSIDIAN);
        vein(plan, -2,-20,33, Face.NORTH, Material.SHROOMLIGHT);
        vein(plan, -10,-24,37, Face.SOUTH, Material.CRYING_OBSIDIAN);
        vein(plan, -5,-12,23, Face.UP, Material.CRYING_OBSIDIAN);
        vein(plan, 11,-15,25, Face.UP, Material.CRYING_OBSIDIAN);
        vein(plan, -2,-13,48, Face.WEST, Material.CRYING_OBSIDIAN);

        // A sunken survey case: amber beacon, orange stripe, dark rubber strips and a broken mast.
        for (int x = -23; x <= -21; x++) {
            for (int y = -23; y <= -21; y++) {
                Pos p = new Pos(x, y, 34);
                if (plan.containsKey(p)) plan.put(p, y == -22 ? Material.ORANGE_CONCRETE : Material.POLISHED_BLACKSTONE);
            }
        }
        plan.put(GOAL, Material.OCHRE_FROGLIGHT);
        plan.put(GOAL.up(), Material.ORANGE_STAINED_GLASS);
        plan.put(GOAL.add(1,0,0), Material.ORANGE_CONCRETE);
        plan.put(GOAL.add(-1,1,0), Material.WAXED_CUT_COPPER);
        station(plan);
        return plan;
    }

    private static void station(Map<Pos, Material> plan) {
        // Recessed lamps, striped toe boards and sealed bronze ribs around a rectangular moon pool.
        for (int y = -1; y <= 4; y++) {
            for (int x = -5; x <= 5; x++) {
                for (int z = -6; z <= 7; z++) {
                    int a = Math.abs(x);
                    boolean frame = a == 5 || z == -6 || z == 7;
                    boolean rib = z == -5 || z == -1 || z == 5;
                    Material b = Material.AIR;
                    if (y == -1) {
                        if (a <= 2 && z >= 0 && z <= 5) b = Material.WATER;
                        else if ((a <= 3 && (z == -1 || z == 6)) || (a == 3 && z >= 0 && z <= 5))
                            b = ((x+z) & 1) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
                        else b = Material.DEEPSLATE_TILES;
                    } else if (frame || y == 4) {
                        b = rib ? Material.WAXED_OXIDIZED_CUT_COPPER : Material.DEEPSLATE_BRICKS;
                        if (y == 1 && !rib) b = Material.WAXED_CUT_COPPER;
                        if (y == 4 && a == 2 && rib) b = Material.SEA_LANTERN;
                        if (y == 2 && (z == 7 || z == -6) && a == 0) b = Material.SEA_LANTERN;
                    } else if (a == 4 && rib) {
                        b = y == 1 ? Material.CYAN_CONCRETE : Material.POLISHED_DEEPSLATE;
                    }
                    plan.put(new Pos(x, y, z), b);
                }
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -1; z <= 6; z++) {
                Material b = Math.abs(x) <= 2 && z >= 0 && z <= 5 ? Material.WATER : Material.DEEPSLATE_TILES;
                plan.put(new Pos(x, -2, z), b);
                if (b == Material.WATER) plan.putIfAbsent(new Pos(x, -3, z), Material.DEEPSLATE_TILES);
            }
        }
        plan.put(new Pos(-3,-2,3), Material.SEA_LANTERN);
        plan.put(new Pos(3,-2,3), Material.SEA_LANTERN);
    }

    private static void vein(Map<Pos, Material> plan, int x, int y, int z, Face direction, Material source) {
        Pos p = new Pos(x, y, z);
        while (plan.get(p) == Material.WATER) p = p.offset(direction);
        if (plan.containsKey(p)) plan.put(p, source);
    }

    private static Material rock(Pos p) {
        int x = p.x, y = p.y, z = p.z;
        double seam = y + Math.sin(x * .4) * .9 + Math.cos(z * .23);
        double grit = noise(x, y, z);
        if (seam > -8) return grit < .22 ? Material.ANDESITE : Material.STONE;
        if (seam > -13) return grit < .18 ? Material.STONE : Material.TUFF;
        if (seam > -20) return grit < .23 ? Material.TUFF : Material.DEEPSLATE;
        return grit < .3 ? Material.SMOOTH_BASALT : Material.DEEPSLATE;
    }

    private static double noise(int x, int y, int z) {
        int hash = x * 736373 + y * 193993 + z * 834427;
        hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
        return ((hash ^ (hash >>> 16)) & 0xffff) / 65535.0;
    }

    private static void bore(Map<Pos, Material> plan, double[][] nodes) {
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
                            if (u*u + v*v + w*w <= edge*edge) plan.put(new Pos(x,y,z), Material.WATER);
                        }
                    }
                }
            }
        }
    }
}
