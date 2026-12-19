package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.minecraft.network.codec.StreamCodec;

/** Server-to-player view of one kingdom (a PlayerView as JSON): public facts plus only the receiving player's own records. */
public record KingdomViewPayload(String json) implements CustomPacketPayload {
    public static final Type<KingdomViewPayload> TYPE = new Type<>(ArtificialSovereignty.id("kingdom_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KingdomViewPayload> CODEC =
        StreamCodec.composite(ByteBufCodecs.stringUtf8(32767), KingdomViewPayload::json, KingdomViewPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
