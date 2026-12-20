package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.construction.BlueprintExpansion;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The panel's Blueprints page: the King's building designs, kept apart from citizen jobs. Read-only. */
final class BlueprintRows {
    private BlueprintRows() {}

    static List<Row> rows(Map<String, Blueprint> blueprints) {
        List<Row> rows = new ArrayList<>();
        for (String id : blueprints.keySet().stream().sorted().toList()) {
            Blueprint blueprint = blueprints.get(id);
            var fields = new LinkedHashMap<String, String>();
            fields.put("own blocks", Integer.toString(blueprint.blocksOrEmpty().size()));
            fields.put("parts", AdminText.list(blueprint.partsOrEmpty().stream().map(Blueprint.Part::blueprint).toList()));
            if (!blueprint.paramsOrEmpty().isEmpty()) fields.put("parameters", AdminText.pairs(blueprint.paramsOrEmpty()));
            fields.put("materials", materials(blueprints, blueprint));
            rows.add(AdminSnapshotBuilder.row(id, id, fields, Map.of()));
        }
        return rows;
    }

    /** Item totals with default parameters and parts expanded, or why the design cannot be expanded. */
    private static String materials(Map<String, Blueprint> blueprints, Blueprint blueprint) {
        try {
            return Materials.of(BlueprintExpansion.expand(blueprints, blueprint, BlueprintExpansion.Options.DEFAULT).blocks()).toString();
        } catch (IllegalArgumentException invalid) {
            return "cannot expand: " + invalid.getMessage();
        }
    }
}
