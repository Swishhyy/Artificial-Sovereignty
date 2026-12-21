package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server-to-operator King positions (KingMarker list as JSON), for map mods. */
public record KingMapPayload(String json) implements CustomPacketPayload {
    public static final Type<KingMapPayload> TYPE = new Type<>(ArtificialSovereignty.id("king_map"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KingMapPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(ClaimMapPayload.MAX_CHARS), KingMapPayload::json, KingMapPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
