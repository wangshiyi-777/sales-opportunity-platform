package com.company.sales.module.agent.service.ai.agentscope.kernel;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link StrictJsonSchemaNormalizer} 纯单元测试：不依赖 Spring / 数据库。
 *
 * <p>覆盖严格结构化输出（json_schema, strict=true）对 schema 的硬要求：
 * 每个 object 补 {@code additionalProperties:false}、{@code required} 补齐全部属性、
 * 递归进 properties/items/$defs；含「自由对象」时返回 null（调用方退回 json_object）。
 */
class StrictJsonSchemaNormalizerTest {

    private static Map<String, Object> objectSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        return schema;
    }

    @Test
    void addsAdditionalPropertiesFalseAndFillsAllRequired() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", Map.of("type", "string"));
        properties.put("age", Map.of("type", "integer"));
        schema.put("properties", properties);
        // 原本只列了子集
        schema.put("required", List.of("name"));

        Map<String, Object> result = StrictJsonSchemaNormalizer.normalize(schema);

        assertEquals(Boolean.FALSE, result.get("additionalProperties"));
        assertEquals(List.of("name", "age"), result.get("required"));
    }

    @Test
    void recursesIntoPropertiesItemsAndDefinitions() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("rows", Map.of(
                "type", "array",
                "items", Map.of("type", "object", "properties", Map.of("id", Map.of("type", "integer")))));
        schema.put("properties", properties);
        Map<String, Object> definitions = new LinkedHashMap<>();
        definitions.put("Addr", Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))));
        schema.put("$defs", definitions);

        Map<String, Object> result = StrictJsonSchemaNormalizer.normalize(schema);

        assertEquals(Boolean.FALSE, result.get("additionalProperties"));
        @SuppressWarnings("unchecked")
        Map<String, Object> itemNode = (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) result.get("properties"))
                .get("rows")).get("items");
        assertEquals(Boolean.FALSE, itemNode.get("additionalProperties"));
        assertEquals(List.of("id"), itemNode.get("required"));
        @SuppressWarnings("unchecked")
        Map<String, Object> addr = (Map<String, Object>) ((Map<String, Object>) result.get("$defs")).get("Addr");
        assertEquals(Boolean.FALSE, addr.get("additionalProperties"));
        assertEquals(List.of("city"), addr.get("required"));
    }

    @Test
    void nullableObjectTypeListStillTreatedAsObject() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("child", new LinkedHashMap<>(Map.of(
                "type", List.of("object", "null"),
                "properties", Map.of("value", Map.of("type", "string")))));
        schema.put("properties", properties);

        Map<String, Object> result = StrictJsonSchemaNormalizer.normalize(schema);

        @SuppressWarnings("unchecked")
        Map<String, Object> child = (Map<String, Object>) ((Map<String, Object>) result.get("properties")).get("child");
        assertEquals(Boolean.FALSE, child.get("additionalProperties"));
        assertEquals(List.of("value"), child.get("required"));
    }

    @Test
    void freeObjectReturnsNullSoCallerCanFallBack() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", Map.of("type", "string"));
        // 没有 properties 的 object：严格模式只能表达成空对象，必须整体退回
        properties.put("extra", Map.of("type", "object"));
        schema.put("properties", properties);

        assertNull(StrictJsonSchemaNormalizer.normalize(schema));
    }

    @Test
    void nestedFreeObjectUnderItemsAlsoReturnsNull() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("rows", Map.of("type", "array", "items", Map.of("type", "object")));
        schema.put("properties", properties);

        assertNull(StrictJsonSchemaNormalizer.normalize(schema));
    }

    @Test
    void bareObjectAtRootReturnsNull() {
        assertNull(StrictJsonSchemaNormalizer.normalize(objectSchema()));
    }

    @Test
    void refNodeIsLeftAsIsAndDoesNotTriggerFallback() {
        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("addr", Map.of("$ref", "#/$defs/Addr"));
        schema.put("properties", properties);
        Map<String, Object> definitions = new LinkedHashMap<>();
        definitions.put("Addr", Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))));
        schema.put("$defs", definitions);

        Map<String, Object> result = StrictJsonSchemaNormalizer.normalize(schema);

        assertNotNull(result);
        @SuppressWarnings("unchecked")
        Map<String, Object> addrRef = (Map<String, Object>) ((Map<String, Object>) result.get("properties")).get("addr");
        assertEquals("#/$defs/Addr", addrRef.get("$ref"));
        assertFalse(addrRef.containsKey("additionalProperties"));
    }

    @Test
    void nullSchemaReturnsNullAndInputIsNotMutated() {
        assertNull(StrictJsonSchemaNormalizer.normalize(null));

        Map<String, Object> schema = objectSchema();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", Map.of("type", "string"));
        properties.put("age", Map.of("type", "integer"));
        schema.put("properties", properties);
        schema.put("required", List.of("name"));

        StrictJsonSchemaNormalizer.normalize(schema);

        // 原 schema 不应被改写
        assertEquals(List.of("name"), schema.get("required"));
        assertFalse(schema.containsKey("additionalProperties"));
    }
}
