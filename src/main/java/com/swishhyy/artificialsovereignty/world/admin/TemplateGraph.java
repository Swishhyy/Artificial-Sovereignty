package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layered layout of a template graph as the panel received it: each state row (one carrying
 * {@link TemplateInspector#EDGES}) becomes a node, placed in the column of its breadth-first distance
 * from the first state (the initial one), and states nothing reaches go in a final column.
 */
public record TemplateGraph(List<Node> nodes, List<Edge> edges, int columns, int totalStates) {
    public record Node(String id, String title, int column, int slot, Map<String, String> fields) {}

    /** An outgoing edge; {@code label} is success, failure, timeout or whenN. */
    public record Edge(String from, String label, String to) {}

    public static TemplateGraph of(List<Row> rows) {
        var states = new LinkedHashMap<String, Row>();
        for (Row row : rows) if (row.fields().containsKey(TemplateInspector.EDGES)) states.put(row.id(), row);
        List<Edge> edges = new ArrayList<>();
        for (Row row : states.values()) edges.addAll(parseEdges(row.id(), row.fields().get(TemplateInspector.EDGES)));
        Map<String, Integer> depth = depths(states.keySet().stream().findFirst().orElse(null), edges, states);
        int unreachedColumn = depth.values().stream().mapToInt(Integer::intValue).max().orElse(-1) + 1;
        var slots = new HashMap<Integer, Integer>();
        List<Node> nodes = new ArrayList<>();
        for (Row row : states.values()) {
            int column = depth.getOrDefault(row.id(), unreachedColumn);
            nodes.add(new Node(row.id(), row.title(), column, slots.merge(column, 1, Integer::sum) - 1, row.fields()));
        }
        int columns = nodes.stream().mapToInt(Node::column).max().orElse(-1) + 1;
        return new TemplateGraph(List.copyOf(nodes), List.copyOf(edges), columns, totalStates(rows, nodes.size()));
    }

    /** The template's state count from the overview row, or the states received when it is missing. */
    private static int totalStates(List<Row> rows, int received) {
        for (Row row : rows)
            if (row.id().equals(TemplateInspector.OVERVIEW_ID)) {
                try {
                    return Math.max(received, Integer.parseInt(row.fields().getOrDefault(TemplateInspector.STATES, "")));
                } catch (NumberFormatException missing) {
                    return received;
                }
            }
        return received;
    }

    /** Parses "label:target, label:target" as written by {@link TemplateInspector}. */
    static List<Edge> parseEdges(String from, String text) {
        List<Edge> edges = new ArrayList<>();
        if (text == null || text.isBlank()) return edges;
        for (String raw : text.split(",")) {
            String pair = raw.strip();
            int separator = pair.indexOf(':');
            if (separator <= 0 || separator == pair.length() - 1) continue;
            edges.add(new Edge(from, pair.substring(0, separator).strip(), pair.substring(separator + 1).strip()));
        }
        return edges;
    }

    private static Map<String, Integer> depths(String root, List<Edge> edges, Map<String, Row> states) {
        var depth = new HashMap<String, Integer>();
        if (root == null) return depth;
        var queue = new ArrayDeque<String>();
        depth.put(root, 0);
        queue.add(root);
        while (!queue.isEmpty()) {
            String state = queue.poll();
            for (Edge edge : edges)
                if (edge.from().equals(state) && states.containsKey(edge.to()) && depth.putIfAbsent(edge.to(), depth.get(state) + 1) == null)
                    queue.add(edge.to());
        }
        return depth;
    }
}
