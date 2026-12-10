package com.aigicrm.architecture.dto;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * 两棵 JSON 树不一样的地方（钉报错时用，让人一眼看到是哪个字段）。
 * 每条形如 $.records[0].name，后面跟着两边的值或者「只在哪一边有」。最多列 {@link #LIMIT} 条。
 */
final class JsonDiff {

    private static final int LIMIT = 20;
    private static final String ONLY_LEFT = "（只在左边有: %s）";
    private static final String ONLY_RIGHT = "（只在右边有: %s）";

    private JsonDiff() {
    }

    static List<String> between(JsonNode left, JsonNode right) {
        return at("$", left, right, new ArrayList<>());
    }

    private static List<String> at(String path, JsonNode left, JsonNode right, List<String> out) {
        if (out.size() >= LIMIT || Objects.equals(left, right)) {
            return out;
        }
        boolean bothObjects = left != null && right != null && left.isObject() && right.isObject();
        boolean bothArrays = left != null && right != null && left.isArray() && right.isArray();
        if (bothObjects) {
            return objects(path, left, right, out);
        }
        if (bothArrays) {
            return arrays(path, left, right, out);
        }
        out.add(path + "（左边 " + left + "，右边 " + right + "）");
        return out;
    }

    private static List<String> objects(String path, JsonNode left, JsonNode right, List<String> out) {
        Map<String, JsonNode> l = entries(left);
        Map<String, JsonNode> r = entries(right);
        for (String name : new TreeSet<>(l.keySet())) {
            if (!r.containsKey(name)) {
                out.add(path + "." + name + String.format(ONLY_LEFT, l.get(name)));
            } else {
                at(path + "." + name, l.get(name), r.get(name), out);
            }
        }
        for (String name : new TreeSet<>(r.keySet())) {
            if (!l.containsKey(name)) {
                out.add(path + "." + name + String.format(ONLY_RIGHT, r.get(name)));
            }
        }
        return out;
    }

    private static List<String> arrays(String path, JsonNode left, JsonNode right, List<String> out) {
        for (int i = 0; i < Math.max(left.size(), right.size()) && out.size() < LIMIT; i++) {
            if (i >= right.size()) {
                out.add(path + "[" + i + "]" + String.format(ONLY_LEFT, left.get(i)));
            } else if (i >= left.size()) {
                out.add(path + "[" + i + "]" + String.format(ONLY_RIGHT, right.get(i)));
            } else {
                at(path + "[" + i + "]", left.get(i), right.get(i), out);
            }
        }
        return out;
    }

    private static Map<String, JsonNode> entries(JsonNode object) {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        object.properties().forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }
}
