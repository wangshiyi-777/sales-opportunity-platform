package com.company.sales.module.channel.service.agent;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 结构化交卷的服务端校验（所有模型一视同仁的兜底）。
 *
 * <p>不管模型走的是 {@code json_schema} / {@code json_object} / 仅提示词，拿回来的文本都要
 * 在这里再对一遍：从文本里抠出 JSON 对象 → 解析 → 检查 schema 的 {@code required} 字段是否都在。
 * 不合格就把错误说明返回给调用方，由它在同一会话里追问一次重交。
 *
 * <p>只做「够用」的校验（顶层 required + 类型粗查），不引第三方校验器：
 * 目的是拦住「模型压根没交 JSON」和「少了必填字段」，不是做完整 JSON Schema 实现。
 */
@Slf4j
@Component
public class StructuredResultValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 校验结果：{@code json} 合格时的解析结果，{@code error} 不合格时的原因 */
    public record Outcome(JsonNode json, String error) {

        public boolean valid() {
            return error == null && json != null;
        }
    }

    /**
     * 从模型输出里取结构化结果。
     *
     * @param raw        模型交上来的原始文本
     * @param schemaJson outputSchema（JSON Schema 文本，可为空——为空只校验「是 JSON 对象」）
     */
    public Outcome validate(String raw, String schemaJson) {
        String candidate = extractJsonObject(raw);
        if (candidate == null) {
            return new Outcome(null, "没有交出 JSON 对象");
        }
        JsonNode json;
        try {
            json = MAPPER.readTree(candidate);
        } catch (Exception invalidJson) {
            return new Outcome(null, "不是合法 JSON：" + invalidJson.getMessage());
        }
        if (json == null || !json.isObject()) {
            return new Outcome(null, "顶层不是 JSON 对象");
        }
        if (schemaJson != null && !schemaJson.isBlank()) {
            String missing = firstMissingRequired(json, schemaJson);
            if (missing != null) {
                return new Outcome(null, "缺少必填字段：" + missing);
            }
        }
        return new Outcome(json, null);
    }

    /** 取第一个「括号配对」的 JSON 对象（忽略字符串里的括号），跳过模型前面的思考文字 */
    static String extractJsonObject(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        int start = content.indexOf('{');
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int index = start; index < content.length(); index++) {
            char current = content.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }
            if (current == '"') {
                inString = true;
            } else if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return content.substring(start, index + 1);
                }
            }
        }
        return null;
    }

    /** 返回第一个缺失的顶层必填字段名；都齐返回 null */
    @SuppressWarnings("unchecked")
    private static String firstMissingRequired(JsonNode json, String schemaJson) {
        try {
            Map<String, Object> schema = MAPPER.readValue(schemaJson, Map.class);
            Object required = schema.get("required");
            if (!(required instanceof List<?> list)) {
                return null;
            }
            List<String> missing = new ArrayList<>();
            for (Object field : list) {
                String name = String.valueOf(field);
                if (json.get(name) == null || json.get(name).isNull()) {
                    missing.add(name);
                }
            }
            return missing.isEmpty() ? null : String.join(", ", missing);
        } catch (Exception invalidSchema) {
            log.warn("[StructuredResultValidator][outputSchema 解析失败，跳过必填校验：{}]",
                    invalidSchema.getMessage());
            return null;
        }
    }

    /** 给「追问重交」用的一句话（带上哪里不合格） */
    public static String retryMessage(String error, String schemaJson) {
        StringBuilder message = new StringBuilder();
        message.append("你上一次的输出不合格：").append(error)
                .append("。请只输出一个符合下面 JSON Schema 的 JSON 对象，不要输出其它内容。");
        if (schemaJson != null && !schemaJson.isBlank()) {
            message.append('\n').append(schemaJson.trim());
        }
        return message.toString();
    }

    /** 便于日志/接口返回：把 JsonNode 转成 Map */
    public static Object toPlain(JsonNode json) {
        return json == null ? null : JsonUtils.parseObject(json.toString(), Object.class);
    }

    /** 顶层字段名，调试用 */
    public static List<String> fieldNames(JsonNode json) {
        if (json == null || !json.isObject()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        Iterator<String> iterator = json.fieldNames();
        iterator.forEachRemaining(names::add);
        return names;
    }
}
