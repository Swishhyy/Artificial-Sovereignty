package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.item.Item;
import java.util.Map;

/**
 * collect_wages: a citizen walks to treasury storage and takes the wages its department is owed
 * (whole days only, up to the server's backpay window). A short treasury pays what it can and is reported.
 */
public final class CollectWagesAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String citizen = context.citizen().uuid;
        var management = context.kingdom().management;
        String department = management == null ? null : management.departmentOf(citizen);
        EconomyRecords economy = context.kingdom().economy();
        EconomyRecords.Wage wage = department == null ? null : economy.wages.get(department);
        if (wage == null) {
            context.report().accept("collect_wages: " + (department == null ? "not in a department" : "department " + department + " has no wage") + ".");
            return Outcome.FAILURE;
        }
        long day = StorageAccess.day(context);
        int maxDays = EconomySettings.active().wageBackpayDays();
        int owed = economy.wageDaysOwed(citizen, department, day, maxDays);
        if (owed == 0) return Outcome.SUCCESS;
        Item item = GatheringSupport.item(wage.item());
        String name = args.containsKey("storage") ? args.get("storage") : treasury(context, wage.item());
        if (name == null) return shortfall(context, department, owed, wage, "no counted treasury storage holds " + wage.item());
        StorageSite site = StorageAccess.site(context, name);
        if (!StorageRegistry.TREASURY.equals(site.category))
            throw new IllegalArgumentException("Storage " + name + " is not of category " + StorageRegistry.TREASURY);
        int before = PhysicalInventory.count(context.actor().getInventory(), item);
        Outcome taken = StorageAccess.take(context, name, site, item, wage.count(), owed * wage.count(), wage.count(), false);
        if (taken == Outcome.RUNNING) return taken;
        if (taken == Outcome.FAILURE) return shortfall(context, department, owed, wage, "treasury " + name + " cannot pay one day");
        int days = (PhysicalInventory.count(context.actor().getInventory(), item) - before) / wage.count();
        economy.paidWages(citizen, department, day, days, maxDays);
        if (days < owed) shortfall(context, department, owed - days, wage, "treasury " + name + " paid only " + days + " of " + owed + " days");
        return Outcome.SUCCESS;
    }

    private static Outcome shortfall(ActionContext context, String department, int days, EconomyRecords.Wage wage, String reason) {
        String text = "Wage shortfall in " + department + ": " + days * wage.count() + " " + wage.item() + " unpaid; " + reason + ".";
        context.report().accept(text);
        // One journal entry per department and day, however often a template retries.
        long day = StorageAccess.day(context);
        if (context.kingdom().economy().wageShortfallDay.put(department, day) instanceof Long last && last == day) return Outcome.FAILURE;
        SovereigntyGame.logEvent(context.server(), context.kingId(), "wages", text);
        return Outcome.FAILURE;
    }

    /** The treasury storage in this dimension indexing the most of the wage item. */
    private static String treasury(ActionContext context, String item) {
        String dimension = Sites.dimension(context.level());
        String best = null;
        int most = 0;
        for (var entry : StorageAccess.registry(context).sites.entrySet()) {
            StorageSite site = entry.getValue();
            if (!StorageRegistry.TREASURY.equals(site.category) || site.destroyed || !site.dimension.equals(dimension)) continue;
            if (site.indexed(item) > most) {
                best = entry.getKey();
                most = site.indexed(item);
            }
        }
        return best;
    }
}
