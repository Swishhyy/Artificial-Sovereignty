package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.config.KingOverrides;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderUsage;
import com.swishhyy.artificialsovereignty.world.admin.AdminWorld;
import com.swishhyy.artificialsovereignty.world.admin.SettingsScopes;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import com.swishhyy.artificialsovereignty.world.observation.ObservationSections;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/** The panel's read-only view of the running game, built per request on the server thread. */
final class GameAdminWorld implements AdminWorld {
    private static final List<EquipmentSlot> SHOWN_SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private final SovereigntyGame game;
    private final MinecraftServer server;

    GameAdminWorld(SovereigntyGame game, MinecraftServer server) {
        this.game = game;
        this.server = server;
    }

    @Override public ModConfiguration configuration() { return game.configuration(); }
    @Override public Map<String, KingdomState> kingdoms() { return game.kingdoms(); }
    @Override public int population() { return game.population(); }
    @Override public long[] serverTickNanos() { return server.getTickTimesNanos(); }
    @Override public float tickRate() { return server.tickRateManager().tickrate(); }
    @Override public String integrity() { return game.integritySummary(); }
    @Override public String providerHealth(ModConfiguration.King king) { return game.providers().healthReport(king); }
    @Override public String performanceReport() { return game.performanceReport(server); }
    @Override public ProviderSettings providerSettings() { return game.providers().settings(); }
    @Override public long providerDay() { return ProviderUsage.utcDay(System.currentTimeMillis()); }
    @Override public WorldAccessSettings worldAccess() { return WorldAccessSettings.active(); }
    @Override public Map<String, Map<String, String>> settingsFiles() { return SettingsScopes.read(game.configDirectory()); }

    @Override public boolean environmentVariableSet(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }

    @Override public SuccessionSettings succession(String kingId) {
        return KingOverrides.active().resolve(kingId, KingOverrides.SUCCESSION, game.successionSettings(), SuccessionSettings.class);
    }

    @Override public Map<String, String> citizenEntity(String uuid) {
        Villager villager = game.villagerEntity(server, uuid);
        if (villager == null) return null;
        var facts = new LinkedHashMap<String, String>();
        facts.put("health", String.format(Locale.ROOT, "%.1f/%.1f", villager.getHealth(), villager.getMaxHealth()));
        facts.put("equipment", equipment(villager));
        facts.put("inventory", WorldActions.describe(villager.getInventory()));
        facts.put("position", villager.blockPosition().toShortString() + " " + villager.level().dimension().identifier());
        return facts;
    }

    @Override public Map<String, String> civilization(String kingId) {
        ModConfiguration config = game.configuration();
        var settings = config.kings().stream().filter(k -> k.id().equals(kingId)).findFirst().orElse(null);
        KingdomState state = game.kingdom(kingId);
        if (settings == null || state == null) return Map.of();
        Villager king = game.kingEntity(server, state);
        return ObservationSections.labelled(new ObservationContext(server, config, settings, state, king, game.kingdoms()));
    }

    private static String equipment(Villager villager) {
        var worn = new LinkedHashMap<String, String>();
        for (EquipmentSlot slot : SHOWN_SLOTS) {
            ItemStack stack = villager.getItemBySlot(slot);
            if (!stack.isEmpty()) worn.put(slot.getName(), BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount());
        }
        return worn.isEmpty() ? "none" : worn.toString();
    }
}
