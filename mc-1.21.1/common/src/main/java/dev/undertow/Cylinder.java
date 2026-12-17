package dev.undertow;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;

/** The four bars are display data. The item component and block entity retain the precise amount. */
public final class Cylinder extends BaseEntityBlock implements SimpleWaterloggedBlock {
    public static final float CAPACITY = CylinderGas.CAPACITY;
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 4);
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);
    public static final MapCodec<Cylinder> CODEC = simpleCodec(Cylinder::new);

    // Each loader sets these once during the corresponding registry event.
    public static Cylinder BLOCK;
    public static BlockItem ITEM;
    static BlockEntityType<CylinderEntity> TYPE;

    Cylinder() {
        this(Properties.of().mapColor(MapColor.METAL).strength(.2f).sound(SoundType.METAL)
            .noOcclusion().forceSolidOff().pushReaction(PushReaction.BLOCK));
    }

    private Cylinder(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WATERLOGGED, false).setValue(LEVEL, 4));
    }

    @Override public MapCodec<Cylinder> codec() { return CODEC; }

    static float bounded(float gas) { return CylinderGas.bounded(gas); }

    public static float gas(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return CAPACITY;
        var tag = data.copyTag();
        return tag.contains("Gas", Tag.TAG_ANY_NUMERIC) ? bounded(tag.getFloat("Gas")) : CAPACITY;
    }

    public static void gas(ItemStack stack, float amount) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putFloat("Gas", bounded(amount)));
    }

    static int level(float gas) { return CylinderGas.level(gas); }
    public static int level(ItemStack stack) { return level(gas(stack)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED, LEVEL);
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        // Use the same tool, enchantment and underwater modifiers as oak leaves.
        return Blocks.OAK_LEAVES.defaultBlockState().getDestroyProgress(player, world, pos);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        boolean wet = ctx.getLevel().getFluidState(ctx.getClickedPos()).is(FluidTags.WATER);
        return defaultBlockState().setValue(WATERLOGGED, wet).setValue(LEVEL, level(ctx.getItemInHand()));
    }

    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor,
                                                LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        return super.updateShape(state, dir, neighbor, world, pos, neighborPos);
    }

    @Override public CylinderEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CylinderEntity(pos, state);
    }

    @Override public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof CylinderEntity tank) tank.setGas(gas(stack));
    }

    @Override public ItemStack getCloneItemStack(LevelReader world, BlockPos pos, BlockState state) {
        var stack = new ItemStack(ITEM);
        if (world.getBlockEntity(pos) instanceof CylinderEntity tank) gas(stack, tank.gas());
        return stack;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                                       Player player, InteractionHand hand, BlockHitResult hit) {
        // A bucket must reach its own use handler to collect or add water.
        if (stack.getItem() instanceof BucketItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer p && !p.isSpectator() &&
                world.getBlockEntity(pos) instanceof CylinderEntity tank) {
            float available = tank.gas();
            float taken = transfer(p, available);
            if (taken > 0) tank.setGas(available - taken);
        }
        return ItemInteractionResult.sidedSuccess(world.isClientSide);
    }

    static float transfer(ServerPlayer player, float available) {
        var cooldown = player.getCooldowns();
        if (player.isSpectator() || cooldown.isOnCooldown(ITEM)) return 0;
        cooldown.addCooldown(ITEM, 8);
        if (available <= 0) {
            Undertow.message(player, "cylinder.empty");
            return 0;
        }
        return Undertow.supply(player, available);
    }
}
