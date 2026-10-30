package com.company.sales.module.agent.service.ai;

import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.enums.ai.StructuredOutputLevel;
import com.company.sales.module.agent.service.ai.provider.AiProviderService;
import io.agentscope.core.formatter.JsonSchema;
import io.agentscope.core.formatter.ResponseFormat;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「测一下」：探测某个模型的结构化输出能力档位。
 *
 * <p>从严到松试：{@code json_schema} → {@code json_object} → {@code prompt_only}。
 * 除了「格式能不能用」，还要过第二关：**带上工具时模型仍会调工具**——不然工具型智能体就废了，
 * 直接降一级。结果写回模型的能力档位。
 *
 * <p>只发一次极小请求，成本可忽略；探测失败（密钥/余额）按最松档位落库，不影响后续使用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiModelStructuredOutputProbe {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final String PROBE_SCHEMA =
            "{\"type\":\"object\",\"properties\":{\"ok\":{\"type\":\"boolean\"}},"
                    + "\"required\":[\"ok\"],\"additionalProperties\":false}";
    private static final String JSON_PROMPT =
            "只输出一个 JSON 对象：{\"ok\":true}。不要输出其它内容，也不要包在代码块里。";
    private static final String TOOL_PROMPT =
            "先用 probe_read 工具读文件 a.txt，然后只输出 {\"ok\":true}。";

    private final AiModelService aiModelService;
    private final AiProviderService aiProviderService;

    /** 探测结果：最终档位 + 是否可用 + 说明 */
    public record ProbeResult(String level, boolean accepted, String detail) {
    }

    /** 探测并把结果写回模型。 */
    public ProbeResult probeAndSave(Long modelId) {
        AiModel model = aiModelService.getById(modelId);
        if (model == null) {
            throw new BusinessException(404, "AI模型不存在");
        }
        ProbeResult result = probe(model);
        aiModelService.updateStructuredOutputLevel(modelId, result.level());
        return result;
    }

    public ProbeResult probe(AiModel model) {
        ProbeResult schema = tryLevel(model, StructuredOutputLevel.JSON_SCHEMA);
        if (schema.accepted()) {
            return schema;
        }
        ProbeResult jsonObject = tryLevel(model, StructuredOutputLevel.JSON_OBJECT);
        if (jsonObject.accepted()) {
            return jsonObject;
        }
        return new ProbeResult(StructuredOutputLevel.PROMPT_ONLY.getCode(), true,
                "严格格式与 JSON 模式都不可用，退回「仅提示词 + 服务端校验」。"
                        + "（json_schema：" + schema.detail() + "）");
    }

    private ProbeResult tryLevel(AiModel model, StructuredOutputLevel level) {
        try {
            ChatModelBase chatModel = aiProviderService.createAgentScopeModel(model);
            GenerateOptions options = optionsFor(level);

            // 第一关：不带工具，看格式收不收、返回的是不是 JSON
            CallOutcome plain = call(chatModel, JSON_PROMPT, List.of(), options);
            if (!plain.json()) {
                return new ProbeResult(level.getCode(), false,
                        "返回不是 JSON：" + truncate(plain.text()));
            }

            // 第二关：带工具，模型还要会调工具，否则降级
            CallOutcome withTool = call(chatModel, TOOL_PROMPT, List.of(probeTool()), options);
            if (!withTool.toolCalled()) {
                return new ProbeResult(level.getCode(), false,
                        "带工具时模型不再调用工具，会拖垮工具型智能体");
            }
            return new ProbeResult(level.getCode(), true, "格式与工具调用都正常");
        } catch (Exception failure) {
            return new ProbeResult(level.getCode(), false, rootMessage(failure));
        }
    }

    private static GenerateOptions optionsFor(StructuredOutputLevel level) {
        return switch (level) {
            case JSON_OBJECT -> GenerateOptions.builder()
                    .responseFormat(ResponseFormat.jsonObject())
                    .build();
            case JSON_SCHEMA -> GenerateOptions.builder()
                    .responseFormat(ResponseFormat.jsonSchema(JsonSchema.builder()
                            .name("probe_result")
                            .schema(probeSchemaMap())
                            .strict(true)
                            .build()))
                    .build();
            case PROMPT_ONLY -> null;
        };
    }

    private static ToolSchema probeTool() {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", Map.of("path", Map.of("type", "string")));
        parameters.put("required", List.of("path"));
        return ToolSchema.builder()
                .name("probe_read")
                .description("读一个文件")
                .parameters(parameters)
                .build();
    }

    private static Map<String, Object> probeSchemaMap() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("ok", Map.of("type", "boolean"));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("ok"));
        schema.put("additionalProperties", false);
        return schema;
    }

    private static CallOutcome call(
            ChatModelBase chatModel, String prompt, List<ToolSchema> tools, GenerateOptions options) {
        List<Msg> messages = List.of(
                Msg.builder().role(MsgRole.USER).textContent(prompt).build());
        StringBuilder text = new StringBuilder();
        boolean[] toolCalled = {false};
        List<ChatResponse> responses = chatModel.stream(messages, tools, options)
                .collectList()
                .block(TIMEOUT);
        if (responses != null) {
            for (ChatResponse response : responses) {
                for (ContentBlock block : response.getContent()) {
                    if (block instanceof ToolUseBlock) {
                        toolCalled[0] = true;
                    } else if (block instanceof io.agentscope.core.message.TextBlock textBlock) {
                        text.append(textBlock.getText());
                    }
                }
            }
        }
        String content = text.toString().trim();
        return new CallOutcome(content, looksLikeJson(content), toolCalled[0]);
    }

    private static boolean looksLikeJson(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        String trimmed = content.trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        return start >= 0 && end > start;
    }

    private static String rootMessage(Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return truncate(message);
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 300 ? value : value.substring(0, 300) + "…";
    }

    private record CallOutcome(String text, boolean json, boolean toolCalled) {
    }
}
