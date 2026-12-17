package dev.undertow.ambient;

import java.util.Properties;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

/** Reads loaded chunks only. No client classes, no block writes and no cached chunk references. */
public final class WaterMap implements CaveWater.World {
    private final World world;
    private final Properties overrides;
    public WaterMap(World world,Properties overrides){
        this.world=world;this.overrides=overrides;
    }
    public boolean wet(int x,int y,int z){
        var pos=new BlockPos(x,y,z);
        if(!world.isChunkLoaded(pos))return false;
        var state=world.getBlockState(pos);
        return state.getFluidState().isIn(FluidTags.WATER) && state.getCollisionShape(world,pos).isEmpty();
    }
    public Sediment surface(int x,int y,int z){
        var pos=new BlockPos(x,y,z);
        if(!world.isChunkLoaded(pos))return null;
        var state=world.getBlockState(pos);
        if(state.getCollisionShape(world,pos).isEmpty() || state.isIn(BlockTags.LEAVES))return null;
        var id=Registries.BLOCK.getId(state.getBlock()).toString();
        return Sediment.identify(id,state.isIn(BlockTags.SAND),state.isIn(BlockTags.DIRT),
            state.isIn(BlockTags.BASE_STONE_OVERWORLD),overrides);
    }
    public int sky(int x,int y,int z){return world.getLightLevel(LightType.SKY,new BlockPos(x,y,z));}
    public int seaLevel(){return world.getSeaLevel();}
}
