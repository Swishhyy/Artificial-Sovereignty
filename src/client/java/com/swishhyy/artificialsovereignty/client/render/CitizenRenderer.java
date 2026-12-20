package com.swishhyy.artificialsovereignty.client.render;

import com.swishhyy.artificialsovereignty.client.skin.AppearanceBook;
import com.swishhyy.artificialsovereignty.client.skin.CitizenAppearance;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Draws citizens with the player model (wide arms), their held items and worn armor, and a skin in their
 * kingdom's colours from the server's appearance data; until that arrives, the name tag's flag mark decides.
 */
public class CitizenRenderer extends HumanoidMobRenderer<Citizen, CitizenRenderState, HumanoidModel<CitizenRenderState>> {
    private static final float SHADOW_RADIUS = 0.5F;

    public CitizenRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), SHADOW_RADIUS);
        addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
            context.getEquipmentRenderer()));
    }

    @Override
    public CitizenRenderState createRenderState() {
        return new CitizenRenderState();
    }

    @Override
    public void extractRenderState(Citizen citizen, CitizenRenderState state, float partialTick) {
        super.extractRenderState(citizen, state, partialTick);
        boolean armed = isWeapon(citizen.getMainHandItem());
        AppearanceBook.Entry entry = AppearanceBook.get(citizen.getUUID());
        if (entry != null) {
            state.skin = CitizenAppearance.Skin.of(citizen.getUUID(), entry.role().armed(armed), entry.primary(), entry.secondary());
            return;
        }
        String name = citizen.getCustomName() == null ? "" : citizen.getCustomName().getString();
        AppearanceRole role = NameTags.isKing(name) ? AppearanceRole.ROYAL : AppearanceRole.COMMONER.armed(armed);
        state.skin = CitizenAppearance.Skin.of(citizen.getUUID(), role, Palette.NO_COLOR, Palette.NO_COLOR);
    }

    @Override
    public Identifier getTextureLocation(CitizenRenderState state) {
        return state.skin == null ? CitizenAppearance.BASE : CitizenAppearance.texture(state.skin);
    }

    private static boolean isWeapon(ItemStack stack) {
        // Axes are left out: woodcutters carry them for work.
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.SPEARS) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
            || stack.is(Items.TRIDENT) || stack.is(Items.MACE);
    }
}
