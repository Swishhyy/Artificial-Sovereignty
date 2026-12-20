package com.swishhyy.artificialsovereignty.client.mixin;

import com.swishhyy.artificialsovereignty.client.skin.SovereignRenderState;
import com.swishhyy.artificialsovereignty.client.skin.CitizenAppearance;
import com.swishhyy.artificialsovereignty.client.skin.AppearanceBook;

import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.ArmorColors;
import com.swishhyy.artificialsovereignty.identity.Outfit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.DyedItemColor;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Draws managed villagers with kingdom appearance from the server's appearance data, falling back to the
 * name tag's flag mark until that data arrives. Ordinary vanilla villagers are unchanged.
 */
@Mixin(VillagerRenderer.class)
public abstract class VillagerRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/npc/villager/Villager;Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;F)V", at = @At("TAIL"))
    private void sovereignty$extract(Villager entity, VillagerRenderState state, float partialTick, CallbackInfo callback) {
        ((SovereignRenderState) state).sovereignty$skin(sovereignty$skinOf(entity));
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)Lnet/minecraft/resources/Identifier;", at = @At("HEAD"), cancellable = true)
    private void sovereignty$texture(VillagerRenderState state, CallbackInfoReturnable<Identifier> callback) {
        CitizenAppearance.Skin skin = ((SovereignRenderState) state).sovereignty$skin();
        if (skin != null) callback.setReturnValue(CitizenAppearance.texture(skin));
    }

    @Unique
    private static CitizenAppearance.Skin sovereignty$skinOf(Villager entity) {
        boolean armed = sovereignty$isWeapon(entity.getMainHandItem());
        AppearanceBook.Entry entry = AppearanceBook.get(entity.getUUID());
        if (entry != null) return CitizenAppearance.Skin.of(entity.getUUID(), entry.role().armed(armed), entry.primary(), entry.secondary(),
            AppearanceBook.outfit(entity.getUUID()), sovereignty$armor(entity));
        String name = entity.getCustomName() == null ? "" : entity.getCustomName().getString();
        if (!name.startsWith(com.swishhyy.artificialsovereignty.identity.NameTags.MARK)) return null;
        AppearanceRole role = com.swishhyy.artificialsovereignty.identity.NameTags.isKing(name) ? AppearanceRole.ROYAL : AppearanceRole.COMMONER.armed(armed);
        return CitizenAppearance.Skin.of(entity.getUUID(), role, Palette.NO_COLOR, Palette.NO_COLOR, Outfit.PLAIN, sovereignty$armor(entity));
    }

    /** Armor the server synced into the villager's equipment slots, as paint colors. */
    @Unique
    private static CitizenAppearance.Armor sovereignty$armor(Villager entity) {
        return new CitizenAppearance.Armor(sovereignty$color(entity.getItemBySlot(EquipmentSlot.HEAD)),
            sovereignty$color(entity.getItemBySlot(EquipmentSlot.CHEST)), sovereignty$color(entity.getItemBySlot(EquipmentSlot.LEGS)),
            sovereignty$color(entity.getItemBySlot(EquipmentSlot.FEET)));
    }

    @Unique
    private static int sovereignty$color(ItemStack stack) {
        if (stack.isEmpty()) return ArmorColors.NONE;
        return ArmorColors.of(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), DyedItemColor.getOrDefault(stack, DyedItemColor.LEATHER_COLOR));
    }

    @Unique
    private static boolean sovereignty$isWeapon(ItemStack stack) {
        // Axes are left out: woodcutters carry them for work.
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.SPEARS) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
            || stack.is(Items.TRIDENT) || stack.is(Items.MACE);
    }
}
