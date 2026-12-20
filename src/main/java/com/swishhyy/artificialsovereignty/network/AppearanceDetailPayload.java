package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import java.util.UUID;

/**
 * Extra appearance of one managed villager, sent beside {@link AppearancePayload} on its own channel so clients
 * that predate it keep decoding the original payload: the outfit ordinal (see identity.Outfit). Nothing private.
 */
public record AppearanceDetailPayload(UUID entity, int outfit) implements CustomPacketPayload {
    public static final Type<AppearanceDetailPayload> TYPE = new Type<>(ArtificialSovereignty.id("appearance_detail"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AppearanceDetailPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, AppearanceDetailPayload::entity,
        ByteBufCodecs.VAR_INT, AppearanceDetailPayload::outfit,
        AppearanceDetailPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
