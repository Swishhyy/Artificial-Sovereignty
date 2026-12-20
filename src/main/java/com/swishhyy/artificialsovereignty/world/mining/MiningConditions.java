package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.gathering.ToolWear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.Set;

/**
 * check_condition extensions for gathering and mining: held tool wear, darkness, block tags (e.g.
 * whether a sapling has grown into a log) and extraction-site status.
 */
public final class MiningConditions {
    static final Set<String> CONDITIONS = Set.of("tool_durability_below", "dark", "block_tag", "site_status");
    private static final int DEFAULT_PERCENT = 10;
    private static final int DEFAULT_DARK_BELOW = 8;
    private static final int MAX_LIGHT = 15;

    private MiningConditions() {}

    public static Set<String> names() {
        return CONDITIONS;
    }

    public static boolean handles(Map<String, String> args) {
        return CONDITIONS.contains(args.get("condition"));
    }

    public static Outcome check(ActionContext context, Map<String, String> args) {
        try {
            return test(context, args) ? Outcome.SUCCESS : Outcome.FAILURE;
        } catch (IllegalArgumentException invalid) {
            return Outcome.FAILURE;
        }
    }

    private static boolean test(ActionContext context, Map<String, String> args) {
        return switch (args.get("condition")) {
            case "tool_durability_below" -> {
                // An empty hand also needs a (new) tool, so it counts as worn out.
                ItemStack held = context.actor().getMainHandItem();
                int percent = GatheringSupport.number(args, "percent", DEFAULT_PERCENT, 1, 100);
                yield held.isEmpty() || (held.isDamageableItem()
                    && ToolWear.percentLeft(held.getDamageValue(), held.getMaxDamage()) < percent);
            }
            case "dark" -> context.level().getMaxLocalRawBrightness(context.actor().blockPosition())
                < GatheringSupport.number(args, "light", DEFAULT_DARK_BELOW, 1, MAX_LIGHT);
            case "block_tag" -> {
                BlockPos pos = GatheringSupport.position(context, args);
                yield GatheringSupport.loaded(context.level(), pos)
                    && context.level().getBlockState(pos).is(TagKey.create(Registries.BLOCK, GatheringSupport.id(args.get("tag"))));
            }
            case "site_status" -> {
                ExtractionSites.Site site = ExtractionSites.of(context.kingdom()).get(args.get("site"));
                yield site != null && site.status == ExtractionSites.Status.parse(args.getOrDefault("status", "active"));
            }
            default -> false;
        };
    }
}
