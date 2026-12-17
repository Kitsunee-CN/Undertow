package dev.undertow;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DivePacket(byte[] data) implements CustomPacketPayload {
    public static final Type<DivePacket> TYPE = new Type<>(Undertow.SYNC);
    public static final StreamCodec<FriendlyByteBuf, DivePacket> CODEC =
        CustomPacketPayload.codec(DivePacket::write, b -> new DivePacket(b.readByteArray(16384)));

    private void write(FriendlyByteBuf b) { b.writeByteArray(data); }
    @Override public Type<DivePacket> type() { return TYPE; }
}
