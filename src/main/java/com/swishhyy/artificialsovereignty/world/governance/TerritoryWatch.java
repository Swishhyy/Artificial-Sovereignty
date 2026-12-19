package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.governance.Visit;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import java.util.List;
import java.util.function.Supplier;

/**
 * Held conditions of a player inside a claim, checked on the kingdom pass: carried and worn items, named
 * zones, curfew, trading with outsiders, exile and detention. Each fires once when it starts (see {@link Visit}).
 */
final class TerritoryWatch {
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    /** Long enough to outlast one kingdom pass, so the effect lapses soon after the player leaves the claim. */
    private static final int DETENTION_EFFECT_TICKS = 40;
    private static final String IMPRISONED = "imprisoned";
    private final LawEnforcement laws;
    private final Supplier<GovernanceSettings> settings;

    TerritoryWatch(LawEnforcement laws, Supplier<GovernanceSettings> settings) {
        this.laws = laws;
        this.settings = settings;
    }

    void observe(MinecraftServer server, String id, KingdomState state, ServerPlayer player, Visit visit) {
        long tick = server.getTickCount();
        for (var entry : List.copyOf(state.government.enforcement.entrySet())) {
            Government.Enforcement rule = entry.getValue();
            boolean present = switch (rule.event()) {
                case "carrying" -> carries(player, rule.item());
                case "wearing" -> wears(player, rule.item());
                case "zone_entry" -> LawEnforcement.inJurisdiction(state, rule, player, player.blockPosition());
                default -> false;
            };
            if (visit.started("law:" + entry.getKey(), present, tick)) laws.enforceRule(server, id, state, player, entry.getKey(), rule, null);
        }
        Polity polity = state.government.polity();
        if (visit.started("curfew", polity.curfew != null && polity.curfew.active(player.level().getOverworldClockTime()), tick))
            laws.enforce(server, id, state, player, "curfew", null);
        if (visit.started("unauthorized_trade", player.containerMenu instanceof MerchantMenu, tick))
            laws.enforce(server, id, state, player, "unauthorized_trade", null);
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        long day = CivicWorld.day(server);
        if (visit.started("exile_violation", justice.exiled(uuid, day), tick)) {
            LawEnforcement.tell(player, id, "You are exiled from this territory until day " + justice.get(uuid).exiledUntilDay + ".");
            laws.enforce(server, id, state, player, "exile_violation", null);
        }
        detention(server, id, state, player, visit, polity.prison, justice.detained(uuid, day));
    }

    /** A detained player who served time inside the prison and walks out commits an escape. */
    private void detention(MinecraftServer server, String id, KingdomState state, ServerPlayer player, Visit visit,
                           Polity.Prison prison, boolean detained) {
        if (!detained || prison == null) {
            visit.hold(IMPRISONED, false);
            return;
        }
        boolean inside = prison.contains(player.level().dimension().identifier().toString(),
            player.getBlockX(), player.getBlockY(), player.getBlockZ());
        if (inside) {
            visit.hold(IMPRISONED, true);
            return;
        }
        if (visit.active(IMPRISONED)) {
            visit.hold(IMPRISONED, false);
            LawEnforcement.tell(player, id, "You left the prison before your sentence ended.");
            laws.enforce(server, id, state, player, "escape", null);
        }
        if (settings.get().playerDetention().equals("effects") && !player.isCreative())
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, DETENTION_EFFECT_TICKS, 1));
    }

    private static boolean carries(ServerPlayer player, String itemId) {
        Item item = Payments.knownItem(itemId);
        return item != null && player.getInventory().contains(stack -> stack.is(item));
    }

    private static boolean wears(ServerPlayer player, String itemId) {
        Item item = Payments.knownItem(itemId);
        return item != null && ARMOR.stream().anyMatch(slot -> player.getItemBySlot(slot).is(item));
    }
}
