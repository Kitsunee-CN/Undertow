package dev.undertow;

import dev.undertow.Karst.Fill;
import dev.undertow.Karst.Material;
import dev.undertow.Karst.Pos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Extends a natural pool floor after vanilla terrain, aquifers and carvers have run. */
public final class KarstFeature extends Feature<NoneFeatureConfiguration> {
    public KarstFeature() {super(NoneFeatureConfiguration.CODEC);}
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        if(!(w instanceof WorldGenRegion) || w.getLevel().dimension()!=Level.OVERWORLD) return false;
        return carve(w,ctx.origin(),ctx.random());
    }

    static boolean carve(WorldGenLevel w,BlockPos origin,RandomSource rng) {
        return Karst.carve(new Access(w,rng),origin.getX(),origin.getZ());
    }

    static boolean carveAllowed(WorldGenLevel w,int x0,int z0,RandomSource rng,boolean[][] allowed) {
        return Karst.carveAllowed(new Access(w,rng),x0,z0,allowed);
    }

    private static final class Access implements Karst.Terrain {
        private final WorldGenLevel world;
        private final RandomSource rng;
        private final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();

        Access(WorldGenLevel world,RandomSource rng) {
            this.world=world;
            this.rng=rng;
        }

        @Override public int nextInt(int bound) { return rng.nextInt(bound); }
        @Override public long nextLong() { return rng.nextLong(); }
        @Override public double nextDouble() { return rng.nextDouble(); }
        @Override public boolean nextBoolean() { return rng.nextBoolean(); }
        @Override public int bottomY() { return world.getMinBuildHeight(); }
        @Override public int seaLevel() { return world.getSeaLevel(); }
        @Override public boolean eligible(int x,int z) {
            var chunk=world.getChunk(x,z);
            return chunk.getPersistedStatus().isBefore(ChunkStatus.FULL) &&
                chunk.getAllReferences().values().stream().allMatch(s->s.isEmpty());
        }

        private BlockPos at(Pos p) { return cursor.set(p.x(),p.y(),p.z()); }
        private boolean water(BlockState s) { return s.is(Blocks.WATER) && s.getFluidState().isSource(); }

        @Override public Material sample(int x,int y,int z) {
            var state=world.getBlockState(cursor.set(x,y,z));
            if(water(state))return Material.STILL_WATER;
            var b=state.getBlock();
            if(b==Blocks.STONE || b==Blocks.DEEPSLATE || b==Blocks.ANDESITE || b==Blocks.DIORITE ||
                b==Blocks.GRANITE || b==Blocks.TUFF || b==Blocks.DRIPSTONE_BLOCK)return Material.STONE;
            if(b==Blocks.SAND || b==Blocks.GRAVEL || b==Blocks.CLAY || b==Blocks.DIRT || b==Blocks.MUD ||
                b==Blocks.SANDSTONE || b==Blocks.RED_SANDSTONE || b==Blocks.RED_SAND)return Material.SEDIMENT;
            return Material.OTHER;
        }
        @Override public boolean writable(Pos p) { return world.ensureCanWrite(at(p)); }
        @Override public boolean falling(Pos p) { return world.getBlockState(at(p)).getBlock() instanceof FallingBlock; }
        @Override public boolean sealed(Pos p) {
            var pos=at(p);
            var state=world.getBlockState(pos);
            return water(state) || (state.getFluidState().isEmpty() && !state.hasBlockEntity() &&
                state.isCollisionShapeFullBlock(world,pos));
        }
        @Override public void set(Pos p,Fill fill) {
            var block=switch(fill) {
                case WATER -> Blocks.WATER;
                case CLAY -> Blocks.CLAY;
                case TUFF -> Blocks.TUFF;
                case ANDESITE -> Blocks.ANDESITE;
            };
            var pos=new BlockPos(p.x(),p.y(),p.z());
            world.setBlock(pos,block.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
