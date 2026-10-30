import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.formatter.JsonSchema;
import io.agentscope.core.formatter.ResponseFormat;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.Toolkit;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 最小验证：ReActAgent 的结构化输出两条路。
 * 用桩模型（不发网络请求）确定性地区分：
 *   CASE1 模型声明支持原生结构化输出 -> 走 doNativeStructuredCall
 *   CASE2 模型不支持 -> 自动退到内置 generate_response 交卷工具
 *   CASE3 平台现在走的 streamEvents（无 schema 重载）能不能带上 schema
 */
public class StructuredProbe {

    static final ObjectMapper M = new ObjectMapper();
    static final String SCHEMA_JSON = "{\"type\":\"object\",\"properties\":{\"module\":{\"type\":\"string\"},\"score\":{\"type\":\"integer\"}},\"required\":[\"module\",\"score\"],\"additionalProperties\":false}";
    static final String GOOD_JSON = "{\"module\":\"商机\",\"score\":7}";

    static class StubModel extends ChatModelBase {
        final boolean nativeFlag;
        final boolean firstCallIsToolCall;
        final List<GenerateOptions> opts = new ArrayList<>();
        final List<List<String>> toolNames = new ArrayList<>();
        int calls = 0;

        StubModel(boolean nativeFlag, boolean firstCallIsToolCall) {
            this.nativeFlag = nativeFlag;
            this.firstCallIsToolCall = firstCallIsToolCall;
            setNativeStructuredOutput(nativeFlag);
            setNativeStructuredOutputWithTools(nativeFlag);
        }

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

            if (firstCallIsToolCall && calls == 1) {
                ToolSchema gen = null;
                if (tools != null) {
                    for (ToolSchema t : tools) {
                        if ("generate_response".equals(t.getName())) {
                            gen = t;
                        }
                    }
                }
                Map<String, Object> args = synthArgs(gen);
                ToolUseBlock block = new ToolUseBlock("call-1", "generate_response", args);
                return Flux.just(ChatResponse.builder().id("r1").content(List.of(block)).finishReason("tool_calls").build());
            }
            TextBlock block = TextBlock.builder().text(GOOD_JSON).build();
            return Flux.just(ChatResponse.builder().id("r2").content(List.of(block)).finishReason("stop").build());
        }

        @SuppressWarnings("unchecked")
        static Map<String, Object> synthArgs(ToolSchema gen) {
            Map<String, Object> args = new LinkedHashMap<>();
            if (gen != null && gen.getParameters() != null) {
                Object props = gen.getParameters().get("properties");
                if (props instanceof Map<?, ?> p) {
                    for (Map.Entry<?, ?> e : p.entrySet()) {
                        Object def = e.getValue();
                        String type = (def instanceof Map<?, ?> m) ? String.valueOf(m.get("type")) : "string";
                        args.put(String.valueOf(e.getKey()), switch (type) {
                            case "integer", "number" -> 7;
                            case "boolean" -> true;
                            case "array" -> List.of();
                            default -> "商机";
                        });
                    }
                }
            }
            if (args.isEmpty()) {
                args.put("module", "商机");
                args.put("score", 7);
            }
            return args;
        }
    }

    static ReActAgent agent(ChatModelBase model, GenerateOptions defaultOpts) {
        ReActAgent.Builder b = ReActAgent.builder()
                .name("probe")
                .sysPrompt("你是探针。")
                .model(model)
                .maxIters(10);
        b.toolkit(new Toolkit());
        if (defaultOpts != null) {
            b.generateOptions(defaultOpts);
        }
        return b.build();
    }

    static ReActAgent agentWithDummyTool(ChatModelBase model, GenerateOptions defaultOpts) {
        Toolkit toolkit = new Toolkit();
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "object");
        params.put("properties", Map.of("path", Map.of("type", "string")));
        params.put("required", List.of("path"));
        toolkit.registerSchema(ToolSchema.builder()
                .name("repo_read")
                .description("读一个文件")
                .parameters(params)
                .build());
        ReActAgent.Builder b = ReActAgent.builder()
                .name("probe")
                .sysPrompt("你是探针。")
                .model(model)
                .maxIters(10);
        b.toolkit(toolkit);
        if (defaultOpts != null) {
            b.generateOptions(defaultOpts);
        }
        return b.build();
    }

    static List<Msg> userMsgs() {
        return List.of(Msg.builder().role(MsgRole.USER).textContent("给我一个模块和分数").build());
    }

    static final java.time.Duration T = java.time.Duration.ofSeconds(15);

    public static void main(String[] args) throws Exception {
        JsonNode schema = M.readTree(SCHEMA_JSON);
        RuntimeContext ctx = RuntimeContext.empty();

        System.out.println(">>> CASE1 native start");
        try {
            StubModel nativeModel = new StubModel(true, false);
            Msg r1 = agent(nativeModel, null).call(userMsgs(), schema, ctx).block(T);
            System.out.println("[CASE1 native] result = " + text(r1));
            System.out.println("[CASE1 native] model calls = " + nativeModel.calls
                    + ", responseFormat passed = "
                    + (nativeModel.opts.isEmpty() ? "NO-CALL" : String.valueOf(nativeModel.opts.get(0).getResponseFormat() != null))
                    + ", tools seen = " + nativeModel.toolNames);
        } catch (Throwable t) {
            System.out.println("[CASE1 native] FAILED: " + t);
        }

        System.out.println(">>> CASE2 fallback start");
        try {
            StubModel fallbackModel = new StubModel(false, true);
            Msg r2 = agent(fallbackModel, null).call(userMsgs(), schema, ctx).block(T);
            System.out.println("[CASE2 fallback] result = " + text(r2));
            System.out.println("[CASE2 fallback] model calls = " + fallbackModel.calls
                    + ", tools seen = " + fallbackModel.toolNames);
        } catch (Throwable t) {
            System.out.println("[CASE2 fallback] FAILED: " + t);
        }

        System.out.println(">>> CASE3 streamEvents (agent with tools, build-time responseFormat)");
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> schemaMap = M.convertValue(schema, Map.class);
            JsonSchema js = JsonSchema.builder().name("probe_out").schema(schemaMap).strict(true).build();
            GenerateOptions def = GenerateOptions.builder().responseFormat(ResponseFormat.jsonSchema(js)).build();
            StubModel streamModel = new StubModel(false, false);
            ReActAgent a3 = agentWithDummyTool(streamModel, def);
            a3.streamEvents(userMsgs(), ctx).blockLast(T);
            System.out.println("[CASE3 streamEvents] model calls = " + streamModel.calls
                    + ", responseFormat passed = "
                    + (streamModel.opts.isEmpty() ? "NO-CALL" : String.valueOf(streamModel.opts.get(0).getResponseFormat() != null))
                    + ", tools seen = " + streamModel.toolNames);
        } catch (Throwable t) {
            System.out.println("[CASE3 streamEvents] FAILED: " + t);
        }

        System.out.println(">>> CASE4 stream(...schema...) (schema-carrying streaming call)");
        try {
            StubModel m4 = new StubModel(false, true);
            ReActAgent a4 = agent(m4, null);
            List<String> events = new ArrayList<>();
            a4.stream(userMsgs(), io.agentscope.core.agent.StreamOptions.defaults(), schema, ctx)
                    .doOnNext(e -> events.add(e.getType() + ":" + e.getMessage().getRole()))
                    .blockLast(T);
            System.out.println("[CASE4 stream+schema] model calls = " + m4.calls
                    + ", tools seen = " + m4.toolNames + ", events = " + events);
        } catch (Throwable t) {
            System.out.println("[CASE4 stream+schema] FAILED: " + t);
        }
        System.out.println(">>> DONE");
        System.exit(0);
    }

    static String text(Msg m) {
        if (m == null) {
            return "<null>";
        }
        StringBuilder sb = new StringBuilder();
        for (ContentBlock b : m.getContent()) {
            sb.append(b).append(" | ");
        }
        return sb.toString();
    }
}
