package dev.undertow;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import static dev.undertow.FlashlightPower.*;

/** Each stack keeps its own charge and switch, even when dropped or traded. */
public final class Flashlight extends Item {
    static Flashlight ITEM;
    Flashlight() { super(new Item.Properties().stacksTo(1)); }

    static FlashlightPower read(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return CHARGED;
        var tag = data.copyTag();
        if (!tag.contains(ENERGY_KEY, Tag.TAG_ANY_NUMERIC)) return CHARGED;
        return new FlashlightPower(tag.getInt(ENERGY_KEY), tag.getBoolean(SWITCH_KEY));
    }

    static void write(ItemStack stack, FlashlightPower power) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putInt(ENERGY_KEY, power.ticks());
            tag.putBoolean(SWITCH_KEY, power.on());
        });
    }

    static void equipDemo(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() == ITEM) return;
        }
        var supplied = inv.add(new ItemStack(ITEM));
        Undertow.message(player, supplied ? "flashlight.demo" : "flashlight.full");
    }

    // One beam. Prefer a switched-on main hand, then an active offhand.
    static int tick(ServerPlayer player) {
        int main = drain(player.getMainHandItem());
        return main > 0 ? main : drain(player.getOffhandItem());
    }

    static int drain(ItemStack stack) {
        if (stack.getItem() != ITEM) return 0;
        var cell = read(stack);
        if (!cell.on()) return 0;
        write(stack, cell.drain());
        return cell.seconds();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
            if (p.isShiftKeyDown() && !p.isUnderWater()) {
                if (world.canSeeSky(p.blockPosition().above())) {
                    write(stack, CHARGED);
                    Undertow.message(p, "flashlight.charged");
                } else Undertow.message(p, "flashlight.recharge");
            } else {
                var cell = read(stack).toggle();
                write(stack, cell);
                p.displayClientMessage(Component.translatable(cell.key(), cell.seconds()), true);
            }
            p.getCooldowns().addCooldown(this, 8);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return read(stack).ticks() < CAPACITY; }
    @Override public int getBarWidth(ItemStack stack) { return read(stack).bars(); }
    @Override public int getBarColor(ItemStack stack) { return read(stack).color(); }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tips, TooltipFlag flag) {
        var cell = read(stack);
        tips.add(Component.translatable(cell.key(), cell.seconds())
            .withStyle(cell.ticks() <= CAPACITY / 5 ? ChatFormatting.RED : ChatFormatting.AQUA));
        if (cell.ticks() > 0) tips.add(Component.translatable("undertow.flashlight.usage").withStyle(ChatFormatting.GRAY));
        if (cell.ticks() > 0 && cell.ticks() < CAPACITY)
            tips.add(Component.translatable("undertow.flashlight.recharge").withStyle(ChatFormatting.GRAY));
    }
}
