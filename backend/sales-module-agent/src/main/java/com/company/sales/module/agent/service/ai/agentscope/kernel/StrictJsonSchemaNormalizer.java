package com.company.sales.module.agent.service.ai.agentscope.kernel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把智能体的 {@code outputSchema} 规范化成 OpenAI「严格结构化输出」能接受的形状。
 *
 * <p>严格模式（{@code response_format = json_schema, strict = true}）对 schema 有硬要求：
 * <ul>
 *   <li><b>每个 object 节点都要 {@code additionalProperties: false}</b>；</li>
 *   <li><b>每个 object 的 {@code required} 必须列出 {@code properties} 的全部 key</b>（不能只列子集）。</li>
 * </ul>
 *
 * <p>探测用的 schema（见 {@code AiModelStructuredOutputProbe#probeSchemaMap()}）本来就是合规的，
 * 所以「测一下」能通过；但各智能体手写的 {@code outputSchema} 常常只给一个 {@code required} 子集，
 * 或把某些字段写成裸 {@code {"type":"object"}}，一旦某个模型被探成 {@code json_schema} 档，
 * 运行时就会因为 schema 不合规被接口拒绝。这里在发出去之前统一补齐。
 *
 * <p>递归范围：{@code properties} / {@code items} / {@code $defs} / {@code definitions} /
 * {@code anyOf} / {@code oneOf} / {@code allOf}。
 */
public final class StrictJsonSchemaNormalizer {

    private static final List<String> ARRAY_KEYWORDS = List.of("anyOf", "oneOf", "allOf");
    private static final List<String> DEFINITION_KEYWORDS = List.of("$defs", "definitions");

    private StrictJsonSchemaNormalizer() {
    }

    /**
     * 递归规范化一个 JSON Schema。
     *
     * @param schema 已解析成 Map 的 JSON Schema（非空）
     * @return 规范化后的新 Map（不修改入参）
     */
    public static Map<String, Object> normalize(Map<String, Object> schema) {
        if (schema == null) {
            return null;
        }
        Object normalized;
        try {
            normalized = normalizeNode(schema);
        } catch (NotStrictExpressible error) {
            // schema 里有「自由对象」（没有 properties 的 object）——严格模式表达不了，
            // 硬补成 required:[] 只会让它只能输出 {}，把深度分析的产出废掉。交给调用方退回 json_object。
            return null;
        }
        if (normalized instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        // 根不是对象（理论上不会发生）：原样返回，由调用方决定怎么退
        return schema;
    }

    /** 内部信号：schema 含自由对象，无法用严格模式表达 */
    private static final class NotStrictExpressible extends RuntimeException {
    }

    @SuppressWarnings("unchecked")
    private static Object normalizeNode(Object node) {
        if (node instanceof Map<?, ?> rawMap) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                map.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return normalizeObject(map);
        }
        if (node instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object item : list) {
                result.add(normalizeNode(item));
            }
            return result;
        }
        return node;
    }

    private static Map<String, Object> normalizeObject(Map<String, Object> node) {
        // 先递归子节点，再处理本节点
        if (node.get("properties") instanceof Map<?, ?> properties) {
            Map<String, Object> normalizedProperties = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : properties.entrySet()) {
                normalizedProperties.put(String.valueOf(entry.getKey()), normalizeNode(entry.getValue()));
            }
            node.put("properties", normalizedProperties);
        }
        if (node.containsKey("items")) {
            node.put("items", normalizeNode(node.get("items")));
        }
        for (String keyword : DEFINITION_KEYWORDS) {
            if (node.get(keyword) instanceof Map<?, ?> definitions) {
                Map<String, Object> normalizedDefinitions = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : definitions.entrySet()) {
                    normalizedDefinitions.put(String.valueOf(entry.getKey()), normalizeNode(entry.getValue()));
                }
                node.put(keyword, normalizedDefinitions);
            }
        }
        for (String keyword : ARRAY_KEYWORDS) {
            if (node.get(keyword) instanceof List<?> list) {
                node.put(keyword, normalizeNode(list));
            }
        }

        if (isObjectNode(node)) {
            if (!node.containsKey("$ref")
                    && (!(node.get("properties") instanceof Map<?, ?> free) || free.isEmpty())) {
                // 没有 properties 的 object（自由对象）：严格模式下只能表达成空对象，会废掉产出
                throw new NotStrictExpressible();
            }
            // 严格模式硬要求：object 一律 additionalProperties=false
            node.put("additionalProperties", false);
            // 严格模式硬要求：required 必须列出 properties 的全部 key（原来是子集就补齐）
            List<String> required = new ArrayList<>();
            if (node.get("properties") instanceof Map<?, ?> propertyMap) {
                for (Object key : propertyMap.keySet()) {
                    required.add(String.valueOf(key));
                }
            }
            node.put("required", required);
        }
        return node;
    }

    /** 是否按 object 处理：{@code type=object}（含 {@code ["object","null"]}），或写了 {@code properties}。 */
    private static boolean isObjectNode(Map<String, Object> node) {
        Object type = node.get("type");
        if (type instanceof String text) {
            return "object".equals(text);
        }
        if (type instanceof List<?> types) {
            for (Object item : types) {
                if ("object".equals(item)) {
                    return true;
                }
            }
        }
        return node.containsKey("properties");
    }
}
