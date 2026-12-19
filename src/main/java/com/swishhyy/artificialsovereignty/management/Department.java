package com.swishhyy.artificialsovereignty.management;

import java.util.List;

/** A King-defined group of citizens. Officers act only inside their own department. */
public final class Department {
    /** Closed set of officer powers; each gates one part of manage_department. */
    public static final List<String> PERMISSIONS = List.of("assign_idle", "release_missing", "report");

    public List<String> members = List.of();
    public List<String> officers = List.of();
    public List<String> permissions = List.of();
    public Integer workerQuota;
    public String defaultTemplate;
    public String lastReport;

    public boolean permits(String permission) {
        return permissions.contains(permission);
    }
}
