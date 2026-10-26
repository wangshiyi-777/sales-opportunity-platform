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
        try {
            Long actor = businessGuard.actorOrSystem();
            jdbcTemplate.update("INSERT INTO channel_ai_run(opportunity_id, actor_user_id, agent_code, model_id,"
                            + " prompt_version, input_references, output_content, status, started_time, ended_time,"
                            + " error_summary, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,NOW(),NOW(),?,?,?,?)",
                    opportunityId, actor, agentCode, modelId == null ? 0L : modelId, promptVersion,
                    JsonUtils.toJsonString(inputReferences == null ? Map.of() : inputReferences),
                    StrUtil.maxLength(output, 60000), status, StrUtil.maxLength(error, 2000),
                    String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
            return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        } catch (RuntimeException error2) {
            return null;
        }
    }

}
