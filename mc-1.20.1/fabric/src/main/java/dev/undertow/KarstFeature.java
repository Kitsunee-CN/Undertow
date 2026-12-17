package dev.undertow;

import dev.undertow.Karst.Fill;
import dev.undertow.Karst.Material;
import dev.undertow.Karst.Pos;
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

    static boolean carve(StructureWorldAccess w,BlockPos origin,Random rng) {
        return Karst.carve(new Access(w,rng),origin.getX(),origin.getZ());
    }

    static boolean carveAllowed(StructureWorldAccess w,int x0,int z0,Random rng,boolean[][] allowed) {
        return Karst.carveAllowed(new Access(w,rng),x0,z0,allowed);
    }

    private static final class Access implements Karst.Terrain {
        private final StructureWorldAccess world;
        private final Random rng;
        private final BlockPos.Mutable cursor=new BlockPos.Mutable();

        Access(StructureWorldAccess world,Random rng) {
            this.world=world;
            this.rng=rng;
        }

        @Override public int nextInt(int bound) { return rng.nextInt(bound); }
        @Override public long nextLong() { return rng.nextLong(); }
        @Override public double nextDouble() { return rng.nextDouble(); }
        @Override public boolean nextBoolean() { return rng.nextBoolean(); }
        @Override public int bottomY() { return world.getBottomY(); }
        @Override public int seaLevel() { return world.getSeaLevel(); }
        @Override public boolean eligible(int x,int z) {
            var chunk=world.getChunk(x,z);
            return !chunk.getStatus().isAtLeast(ChunkStatus.FULL) &&
                chunk.getStructureReferences().values().stream().allMatch(s->s.isEmpty());
        }

        private BlockPos at(Pos p) { return cursor.set(p.x(),p.y(),p.z()); }
        private boolean water(BlockState s) { return s.isOf(Blocks.WATER) && s.getFluidState().isStill(); }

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
        @Override public boolean writable(Pos p) { return world.isValidForSetBlock(at(p)); }
        @Override public boolean falling(Pos p) { return world.getBlockState(at(p)).getBlock() instanceof FallingBlock; }
        @Override public boolean sealed(Pos p) {
            var pos=at(p);
            var state=world.getBlockState(pos);
            return water(state) || (state.getFluidState().isEmpty() && !state.hasBlockEntity() &&
                state.isFullCube(world,pos));
        }
        @Override public void set(Pos p,Fill fill) {
            var block=switch(fill) {
                case WATER -> Blocks.WATER;
                case CLAY -> Blocks.CLAY;
                case TUFF -> Blocks.TUFF;
                case ANDESITE -> Blocks.ANDESITE;
            };
            var pos=new BlockPos(p.x(),p.y(),p.z());
            world.setBlockState(pos,block.getDefaultState(),Block.NOTIFY_LISTENERS|Block.FORCE_STATE);
        }
    }
}
