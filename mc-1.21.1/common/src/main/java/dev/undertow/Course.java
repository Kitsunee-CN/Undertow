package dev.undertow;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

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
            BuiltInRegistries.BLOCK.getOptional(ResourceLocation.withDefaultNamespace(path)).orElseThrow());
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

    public static boolean build(ServerLevel world, BlockPos origin) {
        var min = CourseLayout.MIN;
        var limit = CourseLayout.LIMIT;
        AABB bounds = new AABB(min.x(), min.y(), min.z(), limit.x(), limit.y(), limit.z()).move(origin);
        if(world.players().stream().anyMatch(p->bounds.intersects(p.getBoundingBox())))return false;
        return apply(world, origin, false);
    }

    public static boolean remove(ServerLevel world, BlockPos origin) {
        return apply(world, origin, true);
    }

    private static boolean apply(ServerLevel world, BlockPos origin, boolean remove) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        return CourseLayout.apply(Structure.PLAN, Blocks.AIR, Blocks.WATER, remove, (local, expected) -> {
            BlockPos at = origin.offset(local);
            if (!world.isInWorldBounds(at) || !world.getWorldBorder().isWithinBounds(at)) return false;
            var state = world.getBlockState(at);
            return expected == Blocks.AIR ? state.isAir() : state == expected.defaultBlockState();
        }, (local, block) -> world.setBlock(origin.offset(local), block.defaultBlockState(), flags));
    }
}
