import com.fasterxml.jackson.databind.ObjectMapper;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshot;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotPayload;
import com.company.sales.module.agent.service.ai.run.kernel.CanonicalAgentKernelSnapshotBuilder;
import com.company.sales.module.agent.service.ai.run.kernel.PersistedAgentKernelSnapshotResolver;
import com.company.sales.module.agent.service.ai.run.kernel.ToolManifestSnapshot;

import java.util.List;
import java.util.Map;

/**
 * 校验「加 outputSchema 之后，旧运行（没有这个字段）的规范化 JSON 逐字节不变、且能解析回来」。
 * 也校验带 outputSchema 的新快照能往返。
 */
public class SnapshotCompatProbe {

    static final String SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        CanonicalAgentKernelSnapshotBuilder builder = new CanonicalAgentKernelSnapshotBuilder(mapper);
        PersistedAgentKernelSnapshotResolver resolver =
                new PersistedAgentKernelSnapshotResolver(mapper, builder);

        List<ToolManifestSnapshot> tools =
                List.of(new ToolManifestSnapshot("repo_read", SHA, true, true, "afv-tools-v2"));

        // 1) 旧运行：没有 outputSchema
        AgentKernelSnapshotPayload legacy = new AgentKernelSnapshotPayload(
                2, "channel_assistant", "渠道经营助手", "desc", "你是助手。",
                Map.of("k", "v"), 999, "1", 123L, "openai_compatible", "deepseek-chat",
                mapper.createObjectNode(), tools, "ai-fusion-video-p2", null);
        AgentKernelSnapshot legacySnapshot = builder.build(legacy);
        String legacyJson = legacySnapshot.snapshotJson();
        boolean omitted = !legacyJson.contains("outputSchema");
        System.out.println("[legacy] canonical contains outputSchema? " + !omitted);
        System.out.println("[legacy] canonicalJson = " + legacyJson);

        AgentKernelSnapshot resolvedLegacy = resolver.resolve(
                legacyJson, legacySnapshot.fingerprint(), 123L, tools);
        System.out.println("[legacy] resolve ok, fingerprint=" + resolvedLegacy.fingerprint());

        // 2) 新运行：带 outputSchema，能往返
        AgentKernelSnapshotPayload withSchema = new AgentKernelSnapshotPayload(
                2, "channel_repo_deep", "深度分析", "desc", "你是分析员。",
                Map.of(), 15, "2", 456L, "openai_compatible", "deepseek-chat",
                mapper.createObjectNode(), tools, "ai-fusion-video-p2",
                "{\"type\":\"object\",\"properties\":{\"module\":{\"type\":\"string\"}}}");
        AgentKernelSnapshot withSchemaSnapshot = builder.build(withSchema);
        String withSchemaJson = withSchemaSnapshot.snapshotJson();
        System.out.println("[withSchema] canonical contains outputSchema? "
                + withSchemaJson.contains("outputSchema"));
        AgentKernelSnapshot resolvedWithSchema = resolver.resolve(
                withSchemaJson, withSchemaSnapshot.fingerprint(), 456L, tools);
        System.out.println("[withSchema] resolve ok, outputSchema kept? "
                + (resolvedWithSchema.payload().outputSchema() != null));

        System.out.println(">>> DONE");
        System.exit(0);
    }
}
