package com.swishhyy.artificialsovereignty.world.chat;

import com.swishhyy.artificialsovereignty.chat.ChatText;
import com.swishhyy.artificialsovereignty.chat.MessageTone;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Short, colored chat lines for Kings, citizens and kingdom notices: a King tag in the King's color,
 * then one bounded line. Cut or detailed text is shown in full on hover; King messages and
 * proclamations are also kept in the panel Journal. Model and player text is only ever inserted as literal text.
 */
public final class KingdomChat {
    /** How chat names a kingdom's King and realm; ids until a world is loaded. */
    public record Names(String king, String realm) {}
    /** What a King may say in one message; shown whole rather than cut to the notice length. */
    private static final int MAX_SPEECH_CHARS = 500;
    private static java.util.function.Function<String, Names> names = id -> new Names(id, id);

    private KingdomChat() {}

    public static void names(java.util.function.Function<String, Names> lookup) { names = lookup; }

    public static Names namesOf(String kingId) { return names.apply(kingId); }

    /** What a King said, as {@code [king] speech}. */
    public static Component kingSays(String kingId, String speech) {
        return tag(kingId, namesOf(kingId).king()).append(body(speech, MessageTone.SPEECH, MAX_SPEECH_CHARS));
    }

    /** A citizen's message, as {@code [king citizen] text}. */
    public static Component citizenSays(String kingId, String message) {
        return tag(kingId, namesOf(kingId).realm() + " citizen").append(body(message, MessageTone.ROUTINE, ChatText.MAX_CHAT_CHARS));
    }

    /** A King's proclamation to every player. */
    public static Component proclamation(String kingId, String text) {
        return tag(kingId, namesOf(kingId).king()).append(Component.literal("Proclamation: ").withColor(MessageTone.NOTABLE.rgb()))
            .append(body(text, MessageTone.SPEECH, MAX_SPEECH_CHARS));
    }

    /** A kingdom notice in the given tone; {@code detail}, when not blank, is shown on hover. */
    public static Component notice(String kingId, MessageTone tone, String text, String detail) {
        MutableComponent line = tag(kingId, namesOf(kingId).realm()).append(body(text, tone, ChatText.MAX_CHAT_CHARS));
        return detail == null || detail.isBlank() ? line
            : line.append(Component.literal(" [details]").withColor(MessageTone.ROUTINE.rgb()))
                .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal(detail))));
    }

    public static void broadcast(MinecraftServer server, Component line) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) player.sendSystemMessage(line);
    }

    private static MutableComponent tag(String kingId, String label) {
        return Component.literal("[" + label + "] ").withColor(ChatText.kingColor(kingId));
    }

    private static MutableComponent body(String text, MessageTone tone, int limit) {
        MutableComponent body = Component.literal(ChatText.compact(text, limit)).withColor(tone.rgb());
        if (!ChatText.isCut(text, limit)) return body;
        Component full = Component.literal(text);
        return body.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(full)));
    }
}
