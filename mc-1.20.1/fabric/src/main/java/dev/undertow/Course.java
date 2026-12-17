package dev.undertow;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Map;

/** Connects the shared course layout to this Minecraft version's registry and world. */
public final class Course {
    public static final BlockPos START = position(CourseLayout.START);
    public static final BlockPos GOAL = position(CourseLayout.GOAL);
    public static final float YAW = CourseLayout.YAW;

    private Course() {}

    private static BlockPos position(CourseLayout.Pos p) { return new BlockPos(p.x(), p.y(), p.z()); }

    private static Map<BlockPos, Block> blueprint() {
        return CourseLayout.blueprint(Course::position, path ->
            Registries.BLOCK.getOrEmpty(new Identifier("minecraft", path)).orElseThrow());
    }

    public static boolean contains(BlockPos origin, BlockPos pos) {
        return CourseLayout.contains(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
    }

    private static final class Structure {
        static final Map<BlockPos,Block> PLAN=Map.copyOf(blueprint());
    }

    static boolean reserved(BlockPos origin, BlockPos pos) {
        return origin!=null && contains(origin,pos) && Structure.PLAN.containsKey(pos.subtract(origin));
    }

    public static boolean build(ServerWorld world, BlockPos origin) {
        Box bounds = new Box(origin.add(position(CourseLayout.MIN)), origin.add(position(CourseLayout.LIMIT)));
        if(world.getPlayers().stream().anyMatch(p->bounds.intersects(p.getBoundingBox())))return false;
        return apply(world, origin, false);
    }

    public static boolean remove(ServerWorld world, BlockPos origin) {
        return apply(world, origin, true);
    }

    private static boolean apply(ServerWorld world, BlockPos origin, boolean remove) {
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        return CourseLayout.apply(Structure.PLAN, Blocks.AIR, Blocks.WATER, remove, (local, expected) -> {
            BlockPos at = origin.add(local);
            if (!world.isInBuildLimit(at) || !world.getWorldBorder().contains(at)) return false;
            var state = world.getBlockState(at);
            return expected == Blocks.AIR ? state.isAir() : state == expected.getDefaultState();
        }, (local, block) -> world.setBlockState(origin.add(local), block.getDefaultState(), flags));
    }
}
