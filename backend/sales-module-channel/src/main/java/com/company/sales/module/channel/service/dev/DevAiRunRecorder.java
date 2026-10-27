package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 研发侧 AI 调用记录：每次仓库分析、AI Review 都写一条 channel_ai_run（不存原始差异，只存引用）。
 *
 * @author 渠道经营平台
 */
@Component
public class DevAiRunRecorder {

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;

    /** @return ai_run_id；记录失败不影响主流程 */
    public Long record(String agentCode, Long opportunityId, Long modelId, String promptVersion,
                       Map<String, Object> inputReferences, String output, String status, String error) {
        return record(agentCode, opportunityId, modelId, promptVersion, inputReferences, output, status, error, 0, 0, 0L);
    }

    /** 带用量与耗时的记录 */
    public Long record(String agentCode, Long opportunityId, Long modelId, String promptVersion,
                       Map<String, Object> inputReferences, String output, String status, String error,
                       Integer inputTokens, Integer outputTokens, long durationMs) {
        return record(agentCode, opportunityId, modelId, promptVersion, inputReferences, output, status, error,
                inputTokens, outputTokens, durationMs, null);
    }

    /** 带用量、耗时与「发给模型的完整输入」（已打码，保留 30 天） */
    public Long record(String agentCode, Long opportunityId, Long modelId, String promptVersion,
                       Map<String, Object> inputReferences, String output, String status, String error,
                       Integer inputTokens, Integer outputTokens, long durationMs, String inputContent) {
        try {
            Long actor = businessGuard.actorOrSystem();
            // 用 KeyHolder 直接取回主键：再查一次 LAST_INSERT_ID() 不保证是同一个连接，并发时会拿错
            org.springframework.jdbc.support.KeyHolder keyHolder = new org.springframework.jdbc.support.GeneratedKeyHolder();
            jdbcTemplate.update(connection -> {
                java.sql.PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO channel_ai_run(opportunity_id, actor_user_id, agent_code, model_id,"
                                + " prompt_version, input_references, output_content, status, started_time, ended_time,"
                                + " error_summary, input_tokens, output_tokens, duration_ms, input_content,"
                                + " creator, updater, tenant_id)"
                                + " VALUES(?,?,?,?,?,?,?,?,NOW(),NOW(),?,?,?,?,?,?,?,?)",
                        java.sql.Statement.RETURN_GENERATED_KEYS);
                statement.setObject(1, opportunityId);
                statement.setObject(2, actor);
                statement.setString(3, agentCode);
                statement.setLong(4, modelId == null ? 0L : modelId);
                statement.setString(5, promptVersion);
                statement.setString(6, JsonUtils.toJsonString(inputReferences == null ? Map.of() : inputReferences));
                statement.setString(7, StrUtil.maxLength(output, 20000));
                statement.setString(8, status);
                statement.setString(9, StrUtil.maxLength(error, 2000));
                statement.setInt(10, inputTokens == null ? 0 : inputTokens);
                statement.setInt(11, outputTokens == null ? 0 : outputTokens);
                statement.setLong(12, durationMs);
                statement.setString(13, inputContent);
                statement.setString(14, String.valueOf(actor));
                statement.setString(15, String.valueOf(actor));
                statement.setLong(16, ChannelTenantContext.tenantId());
                return statement;
            }, keyHolder);
            Number key = keyHolder.getKey();
            return key == null ? null : key.longValue();
        } catch (RuntimeException error2) {
            return null;
        }
    }

}
