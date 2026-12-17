package dev.undertow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CylinderEntity extends BlockEntity {
    private float gas;

    CylinderEntity(BlockPos pos, BlockState state) {
        super(Cylinder.TYPE, pos, state);
        gas = state.getValue(Cylinder.LEVEL) * Cylinder.CAPACITY / 4;
    }

    public float gas() { return gas; }

    public void setGas(float amount) {
        gas = Cylinder.bounded(amount);
        setChanged();
        if (level == null || level.isClientSide) return;
        var old = getBlockState();
        var next = old.setValue(Cylinder.LEVEL, Cylinder.level(gas));
        if (old != next) level.setBlock(worldPosition, next, Block.UPDATE_CLIENTS);
        else level.sendBlockUpdated(worldPosition, old, next, Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("Gas", gas);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Gas", Tag.TAG_ANY_NUMERIC)) gas = Cylinder.bounded(tag.getFloat("Gas"));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
