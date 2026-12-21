package com.swishhyy.artificialsovereignty.world.behavior;

import java.util.Set;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;

/** Swings a citizen's arm while it does hands-on work, so players can see it is busy. Purely visual. */
public final class WorkAnimation {
    private static final Set<String> HANDS_ON = Set.of("fell_tree", "mine_block", "mine", "branch_mine", "stair_mine", "tunnel",
        "harvest", "plant", "till", "build", "place_block", "craft", "furnace", "store", "fetch", "transfer_items", "shear",
        "breed", "feed_animal", "milk", "collect_items", "place_banner");
    private static final int SWING_EVERY_TICKS = 10;

    private WorkAnimation() {}

    public static void tick(LivingEntity body, String action, int actionTicks) {
        if (body != null && actionTicks % SWING_EVERY_TICKS == 0 && HANDS_ON.contains(action)) body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
    }
}
