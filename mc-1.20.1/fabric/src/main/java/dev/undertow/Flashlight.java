package dev.undertow;

import java.util.List;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import static dev.undertow.FlashlightPower.*;

/** Each stack keeps its own charge and switch, even when dropped or traded. */
public final class Flashlight extends Item {
    static Flashlight ITEM;
    Flashlight() { super(new Item.Settings().maxCount(1)); }

    static FlashlightPower read(ItemStack stack) {
        var tag = stack.getNbt();
        if (tag == null || !tag.contains(ENERGY_KEY, NbtElement.NUMBER_TYPE)) return CHARGED;
        return new FlashlightPower(tag.getInt(ENERGY_KEY), tag.getBoolean(SWITCH_KEY));
    }

    static void write(ItemStack stack, FlashlightPower power) {
        var tag = stack.getOrCreateNbt();
        tag.putInt(ENERGY_KEY, power.ticks());
        tag.putBoolean(SWITCH_KEY, power.on());
    }

    static void equipDemo(ServerPlayerEntity player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).getItem() == ITEM) return;
        }
        var supplied = inv.insertStack(new ItemStack(ITEM));
        Undertow.message(player, supplied ? "flashlight.demo" : "flashlight.full");
    }

    // One beam. Prefer a switched-on main hand, then an active offhand.
    static int tick(ServerPlayerEntity player) {
        int main = drain(player.getMainHandStack());
        return main > 0 ? main : drain(player.getOffHandStack());
    }

    static int drain(ItemStack stack) {
        if (stack.getItem() != ITEM) return 0;
        var cell = read(stack);
        if (!cell.on()) return 0;
        write(stack, cell.drain());
        return cell.seconds();
    }

    @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        var stack = player.getStackInHand(hand);
        if (player instanceof ServerPlayerEntity p && !p.isSpectator() && !p.getItemCooldownManager().isCoolingDown(this)) {
            if (p.isSneaking() && !p.isSubmergedInWater()) {
                if (world.isSkyVisible(p.getBlockPos().up())) {
                    write(stack, CHARGED);
                    Undertow.message(p, "flashlight.charged");
                } else Undertow.message(p, "flashlight.recharge");
            } else {
                var cell = read(stack).toggle();
                write(stack, cell);
                p.sendMessage(Text.translatable(cell.key(), cell.seconds()), true);
            }
            p.getItemCooldownManager().set(this, 8);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override public boolean isItemBarVisible(ItemStack stack) { return read(stack).ticks() < CAPACITY; }
    @Override public int getItemBarStep(ItemStack stack) { return read(stack).bars(); }
    @Override public int getItemBarColor(ItemStack stack) { return read(stack).color(); }
    @Override public void appendTooltip(ItemStack stack, World world, List<Text> tips, TooltipContext context) {
        var cell = read(stack);
        tips.add(Text.translatable(cell.key(), cell.seconds())
            .formatted(cell.ticks() <= CAPACITY / 5 ? Formatting.RED : Formatting.AQUA));
        if (cell.ticks() > 0) tips.add(Text.translatable("undertow.flashlight.usage").formatted(Formatting.GRAY));
        if (cell.ticks() > 0 && cell.ticks() < CAPACITY)
            tips.add(Text.translatable("undertow.flashlight.recharge").formatted(Formatting.GRAY));
    }
}
