package dev.undertow;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.*;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.*;

import static net.minecraft.state.property.Properties.WATERLOGGED;

/** A single portable cylinder. Level is a visual gauge only. Never round the stored gas. */
public final class Cylinder extends BlockWithEntity implements Waterloggable {
    public static final float CAPACITY=Dive.CAPACITY/2;
    public static final IntProperty LEVEL=IntProperty.of("level",0,4);
    private static final VoxelShape SHAPE=createCuboidShape(4,0,4,12,16,12);
    public static final Cylinder BLOCK=new Cylinder();
    public static final BlockItem ITEM=new CylinderItem(BLOCK);
    static BlockEntityType<CylinderEntity> TYPE;

    static void register() {
        var id=Undertow.id("cylinder");
        Registry.register(Registries.BLOCK,id,BLOCK);
        Registry.register(Registries.ITEM,id,ITEM);
        TYPE=Registry.register(Registries.BLOCK_ENTITY_TYPE,id,
            FabricBlockEntityTypeBuilder.create(CylinderEntity::new,BLOCK).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
            new Identifier("minecraft","tools_and_utilities"))).register(e->e.add(ITEM));
    }

    static float bounded(float gas) {
        return Float.isFinite(gas) ? MathHelper.clamp(gas,0,CAPACITY) : 0;
    }
    public static float gas(ItemStack stack) {
        var tag=stack.getNbt();
        return tag!=null && tag.contains("Gas",NbtElement.NUMBER_TYPE) ? bounded(tag.getFloat("Gas")) : CAPACITY;
    }
    public static void gas(ItemStack stack,float amount) {
        stack.getOrCreateNbt().putFloat("Gas",bounded(amount));
    }
    static int level(float gas) {return MathHelper.ceil(4*bounded(gas)/CAPACITY);}
    public static int level(ItemStack stack) {return level(gas(stack));}

    private Cylinder() {
        super(Settings.create().mapColor(MapColor.IRON_GRAY).strength(.2f).sounds(BlockSoundGroup.METAL)
            .nonOpaque().notSolid().pistonBehavior(PistonBehavior.BLOCK));
        setDefaultState(getStateManager().getDefaultState().with(WATERLOGGED,false).with(LEVEL,4));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) {
        builder.add(WATERLOGGED,LEVEL);
    }
    @Override public BlockRenderType getRenderType(BlockState state) {return BlockRenderType.MODEL;}
    @Override public VoxelShape getOutlineShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        return SHAPE;
    }
    @Override public float calcBlockBreakingDelta(BlockState state,PlayerEntity player,BlockView world,BlockPos pos) {
        // Match the current tool, enchantments, and underwater penalties for actual leaves.
        return Blocks.OAK_LEAVES.getDefaultState().calcBlockBreakingDelta(player,world,pos);
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        boolean wet=ctx.getWorld().getFluidState(ctx.getBlockPos()).isIn(net.minecraft.registry.tag.FluidTags.WATER);
        return getDefaultState().with(WATERLOGGED,wet).with(LEVEL,level(ctx.getStack()));
    }
    @Override public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState state,Direction dir,BlockState neighbor,
                                                          WorldAccess world,BlockPos pos,BlockPos neighborPos) {
        if(state.get(WATERLOGGED))world.scheduleFluidTick(pos,Fluids.WATER,Fluids.WATER.getTickRate(world));
        return super.getStateForNeighborUpdate(state,dir,neighbor,world,pos,neighborPos);
    }
    @Override public CylinderEntity createBlockEntity(BlockPos pos,BlockState state) {
        return new CylinderEntity(pos,state);
    }
    @Override public void onPlaced(World world,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if(!world.isClient && world.getBlockEntity(pos) instanceof CylinderEntity tank) tank.setGas(gas(stack));
    }
    @Override public ItemStack getPickStack(BlockView world,BlockPos pos,BlockState state) {
        var stack=new ItemStack(ITEM);
        if(world.getBlockEntity(pos) instanceof CylinderEntity tank)gas(stack,tank.gas());
        return stack;
    }
    @Override public ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,
                                         Hand hand,BlockHitResult hit) {
        // Preserve ordinary waterlogging and bucket collection.
        if(player.getStackInHand(hand).getItem() instanceof BucketItem)return ActionResult.PASS;
        if(player instanceof ServerPlayerEntity p && !p.isSpectator() &&
                world.getBlockEntity(pos) instanceof CylinderEntity tank) {
            float available=tank.gas();
            float taken=transfer(p,available);
            if(taken>0)tank.setGas(available-taken);
        }
        return ActionResult.success(world.isClient);
    }
    static float transfer(ServerPlayerEntity player,float available) {
        var cooldown=player.getItemCooldownManager();
        if(player.isSpectator() || cooldown.isCoolingDown(ITEM))return 0;
        cooldown.set(ITEM,8);
        if(available<=0) {
            Undertow.message(player,"cylinder.empty");
            return 0;
        }
        return Undertow.supply(player,available);
    }
}
