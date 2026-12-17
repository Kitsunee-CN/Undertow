package dev.undertow;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.*;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;

/** Exact gas persists separately from the four bars of the block model. */
public final class CylinderEntity extends BlockEntity {
    private float gas;
    CylinderEntity(BlockPos pos,BlockState state) {
        super(Cylinder.TYPE,pos,state);
        gas=state.get(Cylinder.LEVEL)*Cylinder.CAPACITY/4;
    }
    public float gas() {return gas;}
    public void setGas(float amount) {
        gas=Cylinder.bounded(amount);
        markDirty();
        if(world==null || world.isClient)return;
        var old=getCachedState();
        var next=old.with(Cylinder.LEVEL,Cylinder.level(gas));
        if(old!=next)world.setBlockState(pos,next,Block.NOTIFY_LISTENERS);
        else world.updateListeners(pos,old,next,Block.NOTIFY_LISTENERS);
    }
    @Override protected void writeNbt(NbtCompound tag) {
        super.writeNbt(tag);
        tag.putFloat("Gas",gas);
    }
    @Override public void readNbt(NbtCompound tag) {
        super.readNbt(tag);
        if(tag.contains("Gas",NbtElement.NUMBER_TYPE))gas=Cylinder.bounded(tag.getFloat("Gas"));
    }
    @Override public NbtCompound toInitialChunkDataNbt() {return createNbt();}
    @Override public BlockEntityUpdateS2CPacket toUpdatePacket() {return BlockEntityUpdateS2CPacket.create(this);}
}
