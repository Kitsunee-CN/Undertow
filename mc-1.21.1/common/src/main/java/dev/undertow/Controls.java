package dev.undertow;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record Controls(byte action) implements CustomPacketPayload {
    public static final Type<Controls> TYPE = new Type<>(Undertow.CONTROL);
    public static final StreamCodec<FriendlyByteBuf, Controls> CODEC =
        CustomPacketPayload.codec(Controls::write, b -> new Controls(b.readByte()));

    private void write(FriendlyByteBuf b) { b.writeByte(action); }
    @Override public Type<Controls> type() { return TYPE; }
}
