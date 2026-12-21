package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.world.navigation.ExploreAction;
import com.swishhyy.artificialsovereignty.world.navigation.RetreatAction;
import com.swishhyy.artificialsovereignty.world.navigation.TravelAction;
import com.swishhyy.artificialsovereignty.world.farming.BreedAction;
import com.swishhyy.artificialsovereignty.world.farming.HarvestPlantAction;
import com.swishhyy.artificialsovereignty.world.farming.MilkAction;
import com.swishhyy.artificialsovereignty.world.farming.ShearAction;
import com.swishhyy.artificialsovereignty.world.gathering.FellTreeAction;
import com.swishhyy.artificialsovereignty.world.gathering.PlantSaplingAction;
import com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction;
import com.swishhyy.artificialsovereignty.world.crafting.ArmorActions;
import com.swishhyy.artificialsovereignty.world.crafting.SmithAction;
import com.swishhyy.artificialsovereignty.world.crafting.StonecutAction;
import java.util.HashMap;
import java.util.Map;

/**
 * Implementations of primitives added after the original core set. Each entry must also be listed
 * in {@link PrimitiveCatalog} so that validation and the King's reference include it.
 */
public final class ActionRegistry {
    private static final Map<String, WorldAction> ACTIONS = new HashMap<>();

    static {
        register("set_var", new SetVarAction());
        register("travel", new TravelAction());
        register("explore", new ExploreAction());
        register("retreat", new RetreatAction());
        register("assess_threat", new com.swishhyy.artificialsovereignty.world.navigation.AssessThreatAction());
        register("follow", new com.swishhyy.artificialsovereignty.world.navigation.FollowAction(false));
        register("escort", new com.swishhyy.artificialsovereignty.world.navigation.FollowAction(true));
        register("pursue", new com.swishhyy.artificialsovereignty.world.navigation.PursueAction());
        register("climb", new com.swishhyy.artificialsovereignty.world.navigation.ClimbAction());
        register("bridge", new com.swishhyy.artificialsovereignty.world.navigation.BridgeAction());
        register("scaffold", new com.swishhyy.artificialsovereignty.world.navigation.ScaffoldAction());
        register("dismantle", new com.swishhyy.artificialsovereignty.world.navigation.DismantleAction());
        register("mount", new com.swishhyy.artificialsovereignty.world.navigation.MountAction());
        register("dismount", new com.swishhyy.artificialsovereignty.world.navigation.DismountAction());
        register("ride", new com.swishhyy.artificialsovereignty.world.navigation.RideAction());
        register("fell_tree", new FellTreeAction());
        register("plant_sapling", new PlantSaplingAction());
        register("select_tool", new SelectToolAction());
        register("harvest_plant", new HarvestPlantAction());
        register("breed", new BreedAction());
        register("shear", new ShearAction());
        register("milk", new MilkAction());
        register("stonecut", new StonecutAction());
        register("smith", new SmithAction());
        register("equip_armor", ArmorActions.EQUIP);
        register("unequip_armor", ArmorActions.UNEQUIP);
        register("claim_task", new com.swishhyy.artificialsovereignty.world.management.ClaimTaskAction());
        register("finish_task", new com.swishhyy.artificialsovereignty.world.management.FinishTaskAction());
        register("manage_department", new com.swishhyy.artificialsovereignty.world.management.ManageDepartmentAction());
        register("attack", new com.swishhyy.artificialsovereignty.world.military.AttackAction());
        register("shoot", new com.swishhyy.artificialsovereignty.world.military.ShootAction());
        register("guard", new com.swishhyy.artificialsovereignty.world.military.GuardAction());
        register("patrol", new com.swishhyy.artificialsovereignty.world.military.PatrolAction());
        register("rally", new com.swishhyy.artificialsovereignty.world.military.RallyAction());
        register("follow_leader", new com.swishhyy.artificialsovereignty.world.military.FollowLeaderAction());
        register("hold_formation", new com.swishhyy.artificialsovereignty.world.military.HoldFormationAction());
        register("scout", new com.swishhyy.artificialsovereignty.world.military.ScoutAction());
        register("request_reinforcement", new com.swishhyy.artificialsovereignty.world.military.RequestReinforcementAction());
        register("answer_alert", new com.swishhyy.artificialsovereignty.world.military.AnswerAlertAction());
        register("drink", new com.swishhyy.artificialsovereignty.world.military.DrinkAction());
        register("throw_potion", new com.swishhyy.artificialsovereignty.world.military.ThrowPotionAction());
        register("hand_over", new com.swishhyy.artificialsovereignty.world.military.HandOverAction());
        register("raze", new com.swishhyy.artificialsovereignty.world.military.RazeAction());
        register("plunder", new com.swishhyy.artificialsovereignty.world.military.PlunderAction());
        register("besiege", new com.swishhyy.artificialsovereignty.world.military.BesiegeAction());
        register("capture", new com.swishhyy.artificialsovereignty.world.military.CaptureAction());
        register("build_project", new com.swishhyy.artificialsovereignty.world.construction.ProjectWorkAction(false));
        register("repair_project", new com.swishhyy.artificialsovereignty.world.construction.ProjectWorkAction(true));
        register("prepare_site", new com.swishhyy.artificialsovereignty.world.construction.PrepareSiteAction());
        register("demolish_project", new com.swishhyy.artificialsovereignty.world.construction.DemolishProjectAction());
        register("operate", new com.swishhyy.artificialsovereignty.world.construction.OperateAction());
        register("haul", new com.swishhyy.artificialsovereignty.world.logistics.HaulAction());
        register("fetch", new com.swishhyy.artificialsovereignty.world.logistics.FetchAction());
        register("store", new com.swishhyy.artificialsovereignty.world.logistics.StoreAction());
        register("hunt_player", new com.swishhyy.artificialsovereignty.world.retaliation.HuntPlayerAction());
        register("harm_pet", new com.swishhyy.artificialsovereignty.world.retaliation.HarmPetAction());
        register("entomb", new com.swishhyy.artificialsovereignty.world.retaliation.EntombAction());
        register("seize_from_container", new com.swishhyy.artificialsovereignty.world.retaliation.SeizeAction());
        register("inventory_storage", new com.swishhyy.artificialsovereignty.world.logistics.InventoryStorageAction());
        register("deliver_request", new com.swishhyy.artificialsovereignty.world.logistics.DeliverRequestAction());
        register("follow_route", new com.swishhyy.artificialsovereignty.world.logistics.FollowRouteAction());
        register("collect_wages", new com.swishhyy.artificialsovereignty.world.logistics.CollectWagesAction());
        register("deliver_to_king", new com.swishhyy.artificialsovereignty.world.logistics.DeliverToKingAction());
        register("light_portal", new com.swishhyy.artificialsovereignty.world.dimensions.LightPortalAction());
        register("use_portal", new com.swishhyy.artificialsovereignty.world.dimensions.UsePortalAction());
        register("mine_tunnel", new com.swishhyy.artificialsovereignty.world.mining.ShaftAction(com.swishhyy.artificialsovereignty.world.mining.ShaftAction.Shape.TUNNEL));
        register("mine_staircase", new com.swishhyy.artificialsovereignty.world.mining.ShaftAction(com.swishhyy.artificialsovereignty.world.mining.ShaftAction.Shape.STAIRCASE));
        register("branch_mine", new com.swishhyy.artificialsovereignty.world.mining.ShaftAction(com.swishhyy.artificialsovereignty.world.mining.ShaftAction.Shape.BRANCH));
        register("explore_cave", new com.swishhyy.artificialsovereignty.world.mining.ExploreCaveAction());
        register("survey_site", new com.swishhyy.artificialsovereignty.world.mining.SurveySiteAction());
        register("eat", new com.swishhyy.artificialsovereignty.world.farming.EatAction());
        register("fish", new com.swishhyy.artificialsovereignty.world.farming.FishAction());
        register("field_cell", new com.swishhyy.artificialsovereignty.world.farming.FieldCellAction());
        register("find_entity", new com.swishhyy.artificialsovereignty.world.livestock.FindEntityAction());
        register("lure", new com.swishhyy.artificialsovereignty.world.livestock.LureAction());
        register("leash", new com.swishhyy.artificialsovereignty.world.livestock.LeashAction());
        register("feed_animal", new com.swishhyy.artificialsovereignty.world.livestock.FeedAnimalAction());
        register("hunt", new com.swishhyy.artificialsovereignty.world.livestock.HuntAction());
        register("treat", new com.swishhyy.artificialsovereignty.world.housing.TreatAction());
        register("alarm", new com.swishhyy.artificialsovereignty.world.housing.AlarmAction());
        register("anvil", new com.swishhyy.artificialsovereignty.world.crafting.AnvilAction());
        register("grindstone", new com.swishhyy.artificialsovereignty.world.crafting.GrindstoneAction());
        register("enchant", new com.swishhyy.artificialsovereignty.world.crafting.EnchantAction());
        register("collect_experience", new com.swishhyy.artificialsovereignty.world.crafting.CollectExperienceAction());
        register("brew", new com.swishhyy.artificialsovereignty.world.crafting.BrewAction());
        register("fill_bottle", new com.swishhyy.artificialsovereignty.world.crafting.FillBottleAction());
        register("loom", new com.swishhyy.artificialsovereignty.world.crafting.LoomAction());
        register("cartography", new com.swishhyy.artificialsovereignty.world.crafting.CartographyAction());
        register("compost", new com.swishhyy.artificialsovereignty.world.crafting.CompostAction());
        register("campfire", new com.swishhyy.artificialsovereignty.world.crafting.CampfireAction());
        register("equip_offhand", com.swishhyy.artificialsovereignty.world.crafting.OffhandActions.EQUIP);
        register("unequip_offhand", com.swishhyy.artificialsovereignty.world.crafting.OffhandActions.UNEQUIP);
        register("raise_shield", com.swishhyy.artificialsovereignty.world.crafting.OffhandActions.RAISE_SHIELD);
        register("call", new com.swishhyy.artificialsovereignty.world.behavior.CallAction());
        register("delegate", new com.swishhyy.artificialsovereignty.world.management.DelegateAction());
        register("arrest", new com.swishhyy.artificialsovereignty.world.governance.ArrestAction());
        register("escort_prisoner", new com.swishhyy.artificialsovereignty.world.governance.EscortAction());
        register("pay_tribute", new com.swishhyy.artificialsovereignty.world.diplomacy.PayTributeAction());
        register("throw_eye", new com.swishhyy.artificialsovereignty.world.dimensions.ThrowEyeAction());
        register("fill_end_portal", new com.swishhyy.artificialsovereignty.world.dimensions.FillEndPortalAction());
        register("use_bucket", new com.swishhyy.artificialsovereignty.world.dimensions.UseBucketAction());
        register("barter_piglin", new com.swishhyy.artificialsovereignty.world.dimensions.BarterPiglinAction());
        register("loom_banner", new com.swishhyy.artificialsovereignty.world.identity.LoomBannerAction());
        register("place_banner", new com.swishhyy.artificialsovereignty.world.identity.PlaceBannerAction());
    }

    private ActionRegistry() {}

    private static void register(String name, WorldAction action) {
        if (!PrimitiveCatalog.contains(name)) throw new IllegalStateException("Primitive not in catalog: " + name);
        if (ACTIONS.put(name, action) != null) throw new IllegalStateException("Duplicate action " + name);
    }

    public static WorldAction get(String name) {
        return ACTIONS.get(name);
    }
}
