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
        register("escort", new com.swishhyy.artificialsovereignty.world.military.EscortAction());
        register("scout", new com.swishhyy.artificialsovereignty.world.military.ScoutAction());
        register("request_reinforcement", new com.swishhyy.artificialsovereignty.world.military.RequestReinforcementAction());
        register("answer_alert", new com.swishhyy.artificialsovereignty.world.military.AnswerAlertAction());
        register("equip_offhand", new com.swishhyy.artificialsovereignty.world.military.EquipOffhandAction());
        register("drink", new com.swishhyy.artificialsovereignty.world.military.DrinkAction());
        register("throw_potion", new com.swishhyy.artificialsovereignty.world.military.ThrowPotionAction());
        register("hand_over", new com.swishhyy.artificialsovereignty.world.military.HandOverAction());
        register("raze", new com.swishhyy.artificialsovereignty.world.military.RazeAction());
        register("plunder", new com.swishhyy.artificialsovereignty.world.military.PlunderAction());
        register("besiege", new com.swishhyy.artificialsovereignty.world.military.BesiegeAction());
        register("capture", new com.swishhyy.artificialsovereignty.world.military.CaptureAction());
        register("build_project", new com.swishhyy.artificialsovereignty.world.construction.ProjectWorkAction(false));
        register("repair_project", new com.swishhyy.artificialsovereignty.world.construction.ProjectWorkAction(true));
        register("haul", new com.swishhyy.artificialsovereignty.world.logistics.HaulAction());
        register("inventory_storage", new com.swishhyy.artificialsovereignty.world.logistics.InventoryStorageAction());
        register("light_portal", new com.swishhyy.artificialsovereignty.world.dimensions.LightPortalAction());
        register("use_portal", new com.swishhyy.artificialsovereignty.world.dimensions.UsePortalAction());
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
