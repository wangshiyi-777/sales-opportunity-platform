import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.formatter.JsonSchema;
import io.agentscope.core.formatter.ResponseFormat;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 真机测试（Cline 等 OpenAI 兼容）：只带 json_schema / json_schema+工具 / json_object 三种情况。
 *
 * 用法：
 *   java -cp "<cp>:." RealModelStructuredProbe <baseUrl> <apiKey> <modelName> [endpointPath]
 * 例：
 *   java ... RealModelStructuredProbe https://api.cline.bot sk-xxx claude-sonnet-4 /v1/chat/completions
 *
 * 只在本地 / 开发环境跑，不要指向生产服务器 146.103.24.138。
 */
public class RealModelStructuredProbe {

    static final ObjectMapper M = new ObjectMapper();
    static final String SCHEMA_JSON = "{\"type\":\"object\",\"properties\":{\"module\":{\"type\":\"string\"},\"score\":{\"type\":\"integer\"}},\"required\":[\"module\",\"score\"],\"additionalProperties\":false}";
    static final String PROMPT = "只输出一个 JSON：module 取「商机」，score 取 7。不要输出其它内容。";

    static String baseUrl;
    static String apiKey;
    static String modelName;
    static String endpointPath;

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.out.println("用法: RealModelStructuredProbe <baseUrl> <apiKey> <modelName> [endpointPath]");
            System.exit(2);
        }
        baseUrl = args[0];
        apiKey = args[1];
        modelName = args[2];
        endpointPath = args.length > 3 ? args[3] : "/v1/chat/completions";

        System.out.println("=== 目标: " + baseUrl + " model=" + modelName + " endpoint=" + endpointPath);

        System.out.println("\n--- 0. 余额/熔断预检（一次极小的真实请求） ---");
        precheck();

        System.out.println("\n--- 1. 只带 json_schema（无工具） ---");
        boolean schemaOk = runCase("json_schema", ResponseFormat.jsonSchema(jsonSchema()), false);

        System.out.println("\n--- 2. json_schema + repo_read 工具 ---");
        if (schemaOk) {
            runCase("json_schema+tools", ResponseFormat.jsonSchema(jsonSchema()), true);
        } else {
            System.out.println("第 1 步没通过，跳过。");
        }

        System.out.println("\n--- 3. 退回 json_object（提示词里带 schema） ---");
        runCase("json_object", ResponseFormat.jsonObject(), false);

        System.out.println("\n=== 完成");
        System.exit(0);
    }

    static JsonSchema jsonSchema() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, Object> schemaMap = M.convertValue(M.readTree(SCHEMA_JSON), Map.class);
        return JsonSchema.builder().name("probe_out").schema(schemaMap).strict(true).build();
    }

    static void precheck() {
        try {
            String url = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            String body = M.writeValueAsString(Map.of(
                    "model", modelName,
                    "messages", List.of(Map.of("role", "user", "content", "ping")),
                    "max_tokens", 1));
            HttpRequest req = HttpRequest.newBuilder(URI.create(url + endpointPath))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
            System.out.println("HTTP " + resp.statusCode() + "  " + truncate(resp.body(), 300));
            if (resp.statusCode() == 401) {
                System.out.println(">>> 密钥无效或未授权，先别继续。");
            } else if (resp.statusCode() == 402 || resp.body().contains("balance")) {
                System.out.println(">>> 疑似余额问题，先别继续。");
            }
        } catch (Exception e) {
            System.out.println("预检失败: " + e);
        }
    }

    static boolean runCase(String label, ResponseFormat format, boolean withTool) {
        try {
            OpenAIChatModel model = OpenAIChatModel.builder()
                    .apiKey(apiKey)
                    .modelName(modelName)
                    .baseUrl(baseUrl)
                    .endpointPath(endpointPath)
                    .stream(true)
                    .build();

            Toolkit toolkit = new Toolkit();
            if (withTool) {
                Map<String, Object> params = new LinkedHashMap<>();
                params.put("type", "object");
                params.put("properties", Map.of("path", Map.of("type", "string")));
                params.put("required", List.of("path"));
                toolkit.registerSchema(ToolSchema.builder()
                        .name("repo_read").description("读一个文件").parameters(params).build());
            }

            HarnessAgent agent = HarnessAgent.builder()
                    .agentId("real_probe")
                    .name("probe")
                    .description("probe")
                    .sysPrompt("你是探针。")
                    .model(model)
                    .toolkit(toolkit)
                    .maxIters(6)
                    .generateOptions(GenerateOptions.builder().responseFormat(format).build())
                    .compaction(CompactionConfig.builder().triggerMessages(0).triggerTokens(100000).build())
                    .disableFilesystemTools().disableShellTool().disableMemoryTools().disableMemoryHooks()
                    .disableSessionPersistence().disableWorkspaceContext().disableAtPathExpansion()
                    .disableSubagents().disableDynamicSubagents().disableToolsConfig()
                    .disableDefaultWorkspaceSkills().disableDynamicSkills().skillsEnabled(false)
                    .build();

            List<String> toolCalls = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            String prompt = PROMPT;
            if (format.getType() != null && format.getType().contains("json_object")) {
                prompt = PROMPT + "\n必须符合这个 JSON Schema：\n" + SCHEMA_JSON;
            }
            agent.streamEvents(List.of(Msg.builder().role(MsgRole.USER).textContent(prompt).build()),
                            RuntimeContext.empty())
                    .doOnNext(e -> {
                        if (e instanceof io.agentscope.core.event.TextBlockDeltaEvent delta) {
                            text.append(delta.getDelta());
                        } else if (e instanceof io.agentscope.core.event.ToolCallStartEvent call) {
                            toolCalls.add(call.getToolCallName());
                        } else if (e instanceof io.agentscope.core.event.AgentResultEvent result) {
                            // 终态消息里通常已含完整文本
                            String s = String.valueOf(result.getResult());
                            if (text.length() == 0) {
                                text.append(s);
                            }
                        }
                    })
                    .blockLast(Duration.ofSeconds(120));

            String out = text.toString().trim();
            System.out.println("[" + label + "] 工具调用 = " + toolCalls);
            System.out.println("[" + label + "] 输出前 400 字 = " + truncate(out, 400));
            boolean compliant = false;
            try {
                JsonNode node = M.readTree(out);
                compliant = node.hasNonNull("module") && node.hasNonNull("score");
            } catch (Exception ignore) {
                // 不是裸 JSON
            }
            System.out.println("[" + label + "] 是合规 JSON（module+score） = " + compliant);
            return compliant;
        } catch (Throwable t) {
            System.out.println("[" + label + "] 失败: " + t);
            Throwable c = t;
            while (c.getCause() != null && c.getCause() != c) {
                c = c.getCause();
            }
            System.out.println("[" + label + "] 根因: " + c.getClass().getSimpleName() + " - " + truncate(String.valueOf(c.getMessage()), 300));
            return false;
        }
    }

    static String truncate(String s, int n) {
        if (s == null) {
            return "null";
        }
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
