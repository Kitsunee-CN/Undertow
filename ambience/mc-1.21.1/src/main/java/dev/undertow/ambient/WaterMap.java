package dev.undertow.ambient;

import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/** Reads loaded chunks only. No client classes, no block writes and no cached chunk references. */
public final class WaterMap implements CaveWater.World {
    private final Level world;
    private final Properties overrides;
    public WaterMap(Level world,Properties overrides){
        this.world=world;this.overrides=overrides;
    }
    public boolean wet(int x,int y,int z){
        var pos=new BlockPos(x,y,z);
        if(!world.hasChunkAt(pos))return false;
        var state=world.getBlockState(pos);
        return state.getFluidState().is(FluidTags.WATER) && state.getCollisionShape(world,pos).isEmpty();
    }
    public Sediment surface(int x,int y,int z){
        var pos=new BlockPos(x,y,z);
        if(!world.hasChunkAt(pos))return null;
        var state=world.getBlockState(pos);
        if(state.getCollisionShape(world,pos).isEmpty() || state.is(BlockTags.LEAVES))return null;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return Sediment.identify(id,state.is(BlockTags.SAND),state.is(BlockTags.DIRT),
            state.is(BlockTags.BASE_STONE_OVERWORLD),overrides);
    }
    public int sky(int x,int y,int z){return world.getBrightness(LightLayer.SKY,new BlockPos(x,y,z));}
    public int seaLevel(){return world.getSeaLevel();}
}
