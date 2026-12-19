package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server-to-admin status view. Never includes API keys or CLI arguments. */
public record AdminSnapshot(String json) implements CustomPacketPayload {
    public static final Type<AdminSnapshot> TYPE = new Type<>(ArtificialSovereignty.id("admin_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminSnapshot> CODEC =
        StreamCodec.composite(ByteBufCodecs.stringUtf8(32767), AdminSnapshot::json, AdminSnapshot::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
