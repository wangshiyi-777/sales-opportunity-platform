import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.formatter.JsonSchema;
import io.agentscope.core.formatter.ResponseFormat;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 最小验证（HarnessAgent 版）：按平台真实建法（AgentScopeHarnessFactory 的 flags + compaction），
 * 确认路线 A 的 responseFormat 在 HarnessAgent 的 streamEvents 上照样透传给模型。
 */
public class HarnessProbe {

    static final ObjectMapper M = new ObjectMapper();
    static final String SCHEMA_JSON = "{\"type\":\"object\",\"properties\":{\"module\":{\"type\":\"string\"},\"score\":{\"type\":\"integer\"}},\"required\":[\"module\",\"score\"],\"additionalProperties\":false}";
    static final String GOOD_JSON = "{\"module\":\"商机\",\"score\":7}";

    static class StubModel extends ChatModelBase {
        final List<GenerateOptions> opts = new ArrayList<>();
        final List<List<String>> toolNames = new ArrayList<>();
        int calls = 0;

        @Override
        public String getModelName() {
            return "stub";
        }

        @Override
        protected Flux<ChatResponse> doStream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            calls++;
            opts.add(options);
            List<String> names = new ArrayList<>();
            if (tools != null) {
                for (ToolSchema t : tools) {
                    names.add(t.getName());
                }
            }
            toolNames.add(names);
            TextBlock block = TextBlock.builder().text(GOOD_JSON).build();
            return Flux.just(ChatResponse.builder().id("r").content(List.of(block)).finishReason("stop").build());
        }
    }

    static HarnessAgent harness(ChatModelBase model, GenerateOptions opts) {
        Toolkit toolkit = new Toolkit();
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "object");
        params.put("properties", Map.of("path", Map.of("type", "string")));
        params.put("required", List.of("path"));
        toolkit.registerSchema(ToolSchema.builder().name("repo_read").description("读一个文件").parameters(params).build());

        HarnessAgent.Builder b = HarnessAgent.builder()
                .agentId("channel_repo_probe")
                .name("probe")
                .description("probe")
                .sysPrompt("你是探针。")
                .model(model)
                .toolkit(toolkit)
                .maxIters(10)
                .compaction(CompactionConfig.builder().triggerMessages(0).triggerTokens(100000).build())
                .disableFilesystemTools()
                .disableShellTool()
                .disableMemoryTools()
                .disableMemoryHooks()
                .disableSessionPersistence()
                .disableWorkspaceContext()
                .disableAtPathExpansion()
                .disableSubagents()
                .disableDynamicSubagents()
                .disableToolsConfig()
                .disableDefaultWorkspaceSkills()
                .disableDynamicSkills()
                .skillsEnabled(false);
        if (opts != null) {
            b.generateOptions(opts);
        }
        return b.build();
    }

    static List<Msg> userMsgs() {
        return List.of(Msg.builder().role(MsgRole.USER).textContent("给我一个模块和分数").build());
    }

    public static void main(String[] args) throws Exception {
        JsonNode schema = M.readTree(SCHEMA_JSON);
        RuntimeContext ctx = RuntimeContext.empty();
        @SuppressWarnings("unchecked")
        Map<String, Object> schemaMap = M.convertValue(schema, Map.class);
        JsonSchema js = JsonSchema.builder().name("probe_out").schema(schemaMap).strict(true).build();
        GenerateOptions def = GenerateOptions.builder().responseFormat(ResponseFormat.jsonSchema(js)).build();

        System.out.println(">>> HarnessAgent + streamEvents + build-time responseFormat");
        try {
            StubModel model = new StubModel();
            HarnessAgent agent = harness(model, def);
            List<String> events = new ArrayList<>();
            agent.streamEvents(userMsgs(), ctx)
                    .doOnNext(e -> events.add(String.valueOf(e.getType())))
                    .blockLast(java.time.Duration.ofSeconds(15));
            System.out.println("[HARNESS] model calls = " + model.calls
                    + ", responseFormat passed = "
                    + (model.opts.isEmpty() ? "NO-CALL" : String.valueOf(model.opts.get(0).getResponseFormat() != null))
                    + ", tools seen = " + model.toolNames
                    + ", events = " + events);
        } catch (Throwable t) {
            System.out.println("[HARNESS] FAILED: " + t);
            t.printStackTrace(System.out);
        }

        System.out.println(">>> HarnessAgent WITHOUT responseFormat (baseline)");
        try {
            StubModel model = new StubModel();
            HarnessAgent agent = harness(model, null);
            agent.streamEvents(userMsgs(), ctx).blockLast(java.time.Duration.ofSeconds(15));
            System.out.println("[HARNESS-NO-SCHEMA] model calls = " + model.calls
                    + ", responseFormat passed = "
                    + (model.opts.isEmpty() ? "NO-CALL" : String.valueOf(model.opts.get(0).getResponseFormat() != null))
                    + ", tools seen = " + model.toolNames);
        } catch (Throwable t) {
            System.out.println("[HARNESS-NO-SCHEMA] FAILED: " + t);
        }
        System.out.println(">>> DONE");
        System.exit(0);
    }
}
