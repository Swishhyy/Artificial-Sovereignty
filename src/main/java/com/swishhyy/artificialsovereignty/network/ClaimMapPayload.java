package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server-to-client claim circles of every standing kingdom (ClaimShape list as JSON), for map mods. Nothing private. */
public record ClaimMapPayload(String json) implements CustomPacketPayload {
    public static final int MAX_CHARS = 65_536;
    public static final Type<ClaimMapPayload> TYPE = new Type<>(ArtificialSovereignty.id("claim_map"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimMapPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(MAX_CHARS), ClaimMapPayload::json, ClaimMapPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
