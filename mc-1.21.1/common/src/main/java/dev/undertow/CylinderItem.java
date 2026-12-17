package dev.undertow;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

final class CylinderItem extends BlockItem {
    CylinderItem(Block block) { super(block, new Item.Properties().stacksTo(1)); }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        var player = ctx.getPlayer();
        if (player != null && player.isShiftKeyDown()) return use(ctx.getLevel(), player, ctx.getHand()).getResult();
        return super.useOn(ctx);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
            if (p.isShiftKeyDown() && !p.isUnderWater()) {
                if (world.canSeeSky(p.blockPosition().above())) {
                    Cylinder.gas(stack, Cylinder.CAPACITY);
                    Undertow.message(p, "cylinder.filled");
                } else Undertow.message(p, "cylinder.refill");
                p.getCooldowns().addCooldown(this, 12);
            } else {
                float available = Cylinder.gas(stack);
                float taken = Cylinder.transfer(p, available);
                if (taken > 0) Cylinder.gas(stack, available - taken);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return Cylinder.gas(stack) < Cylinder.CAPACITY; }
    @Override public int getBarWidth(ItemStack stack) { return Mth.ceil(13 * Cylinder.gas(stack) / Cylinder.CAPACITY); }
    @Override public int getBarColor(ItemStack stack) { return Cylinder.level(stack) <= 1 ? 0xff765e : 0x78e9db; }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                          List<Component> tooltip, TooltipFlag flag) {
        int percent = Mth.ceil(100 * Cylinder.gas(stack) / Cylinder.CAPACITY);
        tooltip.add(Component.translatable("undertow.cylinder.gas", percent)
            .withStyle(percent <= 25 ? ChatFormatting.RED : ChatFormatting.AQUA));
        if (percent > 0) tooltip.add(Component.translatable("undertow.cylinder.transfer").withStyle(ChatFormatting.GRAY));
        if (percent < 100) tooltip.add(Component.translatable("undertow.cylinder.refill").withStyle(ChatFormatting.GRAY));
    }
}
