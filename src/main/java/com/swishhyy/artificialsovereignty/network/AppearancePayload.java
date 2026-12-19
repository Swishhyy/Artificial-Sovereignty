package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import java.util.UUID;

/**
 * Server-to-client appearance of one managed villager the player tracks: its kingdom, role ordinal
 * (see AppearanceRole) and kingdom colors as 0xRRGGBB, or Palette.NO_COLOR. Contains nothing private.
 */
public record AppearancePayload(UUID entity, String kingdom, int role, int primary, int secondary) implements CustomPacketPayload {
    public static final int MAX_KINGDOM = 40;
    public static final Type<AppearancePayload> TYPE = new Type<>(ArtificialSovereignty.id("appearance"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AppearancePayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, AppearancePayload::entity,
        ByteBufCodecs.stringUtf8(MAX_KINGDOM), AppearancePayload::kingdom,
        ByteBufCodecs.VAR_INT, AppearancePayload::role,
        ByteBufCodecs.INT, AppearancePayload::primary,
        ByteBufCodecs.INT, AppearancePayload::secondary,
        AppearancePayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
