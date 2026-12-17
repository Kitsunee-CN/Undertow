package dev.undertow;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class StorageTest {
    private static void worldSettings() {
        var source=new Station();
        source.origin=new net.minecraft.core.BlockPos(-2334,250,4520);
        var uid=java.util.UUID.randomUUID();
        source.tickets.put(uid,new Station.Ticket(82.5,-11,423.5,-168,23));
        var tag=source.save(new net.minecraft.nbt.CompoundTag(),null);
        assert !tag.contains("DiveRules");
        var restored=Station.load(tag,null);
        assert restored.rules.isDefault() && restored.tickets.equals(source.tickets) && source.origin.equals(restored.origin);
        source.rules.set(DiveRules.Key.lampFailure,0);
        source.rules.set(DiveRules.Key.reelRadius,27);
        source.rules.set(DiveRules.Key.demoLampFailure,0);
        source.save(tag,null);
        restored=Station.load(tag,null);
        assert !restored.rules.isDefault() && restored.rules.token().equals(source.rules.token());
        assert source.tickets.equals(restored.tickets) && source.origin.equals(restored.origin);
        restored.rules.defaults();
        assert !restored.save(tag,null).contains("DiveRules");
        System.out.println("Existing station, return tickets, defaults and custom settings round trip passed.");
    }

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        worldSettings();
        // A vanilla stack lets us exercise the real data format without a loader registry event.
        var original = new ItemStack(Items.SPYGLASS);
        assert Flashlight.read(original).equals(FlashlightPower.CHARGED);
        var partial = new FlashlightPower(1077, true);
        Flashlight.write(original, partial);
        var copy = original.copy();
        assert Flashlight.read(copy).equals(partial);
        Flashlight.write(copy, new FlashlightPower(0, true));
        assert Flashlight.read(copy).equals(new FlashlightPower(0, false));
        assert Flashlight.read(original).equals(partial);
        Flashlight.write(copy, FlashlightPower.CHARGED);
        assert Flashlight.read(copy).equals(FlashlightPower.CHARGED);
    }
}
