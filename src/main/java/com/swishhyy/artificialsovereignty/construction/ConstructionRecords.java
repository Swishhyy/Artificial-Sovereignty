package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import java.util.LinkedHashMap;
import java.util.Map;

/** A kingdom's construction projects and registered storage; null in saves made before they existed. */
public final class ConstructionRecords {
    public static final int MAX_PROJECTS = 16;

    public Map<String, ConstructionProject> projects = new LinkedHashMap<>();
    public StorageRegistry storage = new StorageRegistry();

    public StorageRegistry storage() {
        if (storage == null) storage = new StorageRegistry();
        return storage;
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        for (ConstructionProject project : projects.values()) {
            if (!text.isEmpty()) text.append("; ");
            text.append(project.summary());
        }
        return text.toString();
    }
}
