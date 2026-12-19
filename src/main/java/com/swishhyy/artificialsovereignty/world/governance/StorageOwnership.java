package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;

/**
 * The King's ownership policy for registered storage: public and crown storage serve every citizen;
 * department storage only that department's members and officers (and the King).
 */
public final class StorageOwnership {
    private static final String DEPARTMENT = "department:";

    private StorageOwnership() {}

    /** Throws IllegalArgumentException when the acting citizen may not take from this storage. */
    public static void requireAccess(ActionContext context, String storage) {
        String owner = context.kingdom().government.polity().owner(storage);
        if (!owner.startsWith(DEPARTMENT) || context.citizen() == context.kingdom().kingBehavior) return;
        String id = owner.substring(DEPARTMENT.length());
        Department department = context.kingdom().management == null ? null : context.kingdom().management.departments.get(id);
        String uuid = context.citizen().uuid;
        if (department == null || !department.members.contains(uuid) && !department.officers.contains(uuid))
            throw new IllegalArgumentException("storage " + storage + " belongs to department " + id + "; only its members may take from it");
    }
}
