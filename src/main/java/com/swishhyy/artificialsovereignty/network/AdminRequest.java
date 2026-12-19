package com.swishhyy.artificialsovereignty.network;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client-to-server request for one panel page. The server re-validates every field and the sender's permission. */
public record AdminRequest(String page, String king, int offset, String text, String category) implements CustomPacketPayload {
    public static final int MAX_PAGE_CHARS = 16;
    public static final int MAX_ID_CHARS = 40;
    public static final int MAX_TEXT_CHARS = 64;
    public static final Type<AdminRequest> TYPE = new Type<>(ArtificialSovereignty.id("admin_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminRequest> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(MAX_PAGE_CHARS), AdminRequest::page,
        ByteBufCodecs.stringUtf8(MAX_ID_CHARS), AdminRequest::king,
        ByteBufCodecs.VAR_INT, AdminRequest::offset,
        ByteBufCodecs.stringUtf8(MAX_TEXT_CHARS), AdminRequest::text,
        ByteBufCodecs.stringUtf8(MAX_ID_CHARS), AdminRequest::category,
        AdminRequest::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
