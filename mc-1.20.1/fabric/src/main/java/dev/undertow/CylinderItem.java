package dev.undertow;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

final class CylinderItem extends BlockItem {
    CylinderItem(Block block) {super(block,new Item.Settings().maxCount(1));}
    @Override public ActionResult useOnBlock(ItemUsageContext ctx) {
        var player=ctx.getPlayer();
        if(player!=null && player.isSneaking())return use(ctx.getWorld(),player,ctx.getHand()).getResult();
        return super.useOnBlock(ctx);
    }
    @Override public TypedActionResult<ItemStack> use(World world,PlayerEntity player,Hand hand) {
        var stack=player.getStackInHand(hand);
        if(player instanceof ServerPlayerEntity p && !p.isSpectator() && !p.getItemCooldownManager().isCoolingDown(this)) {
            if(p.isSneaking() && !p.isSubmergedInWater()) {
                if(world.isSkyVisible(p.getBlockPos().up())) {
                    Cylinder.gas(stack,Cylinder.CAPACITY);
                    Undertow.message(p,"cylinder.filled");
                } else Undertow.message(p,"cylinder.refill");
                p.getItemCooldownManager().set(this,12);
            } else {
                float available=Cylinder.gas(stack);
                float taken=Cylinder.transfer(p,available);
                if(taken>0)Cylinder.gas(stack,available-taken);
            }
        }
        return TypedActionResult.success(stack,world.isClient);
    }
    @Override public boolean isItemBarVisible(ItemStack stack) {return Cylinder.gas(stack)<Cylinder.CAPACITY;}
    @Override public int getItemBarStep(ItemStack stack) {return MathHelper.ceil(13*Cylinder.gas(stack)/Cylinder.CAPACITY);}
    @Override public int getItemBarColor(ItemStack stack) {return Cylinder.level(stack)<=1 ? 0xff765e : 0x78e9db;}
    @Override public void appendTooltip(ItemStack stack,World world,List<Text> tooltip,TooltipContext context) {
        int percent=MathHelper.ceil(100*Cylinder.gas(stack)/Cylinder.CAPACITY);
        tooltip.add(Text.translatable("undertow.cylinder.gas",percent)
            .formatted(percent<=25?Formatting.RED:Formatting.AQUA));
        if(percent>0)tooltip.add(Text.translatable("undertow.cylinder.transfer").formatted(Formatting.GRAY));
        if(percent<100)tooltip.add(Text.translatable("undertow.cylinder.refill").formatted(Formatting.GRAY));
    }
}
