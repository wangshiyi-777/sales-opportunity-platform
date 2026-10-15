package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务助手写工具的执行台账（表 channel_agent_tool_exec），一次工具调用（runId + toolCallId）一行：
 * <ul>
 *   <li>确认时记下用户在卡片上修改的字段，执行时合并；</li>
 *   <li>执行成功后记下结果，同一调用重放/重试时直接返回结果，不会重复写业务数据；</li>
 *   <li>执行失败记为 failed，可再次执行。</li>
 * </ul>
 */
@Service
public class ChannelAgentToolLedger {

    public static final String CONFIRMED = "confirmed";
    public static final String EXECUTED = "executed";
    public static final String FAILED = "failed";

    @Resource
    private JdbcTemplate jdbcTemplate;

    public record Entry(Long userId, String toolName, String status, Map<String, Object> overrides, String result) {
    }

    public Entry find(String runId, String toolCallId) {
        List<Entry> rows = jdbcTemplate.query("SELECT user_id, tool_name, status, override_fields, result_text FROM channel_agent_tool_exec"
                        + " WHERE tenant_id=? AND run_id=? AND tool_call_id=? AND deleted=0",
                (rs, index) -> new Entry(rs.getLong("user_id"), rs.getString("tool_name"), rs.getString("status"),
                        parse(rs.getString("override_fields")), rs.getString("result_text")),
                tenant(), runId, toolCallId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 记录用户确认时修改的字段；已执行的调用不再改动 */
    public void saveOverrides(String runId, String toolCallId, String toolName, Long userId, Map<String, Object> overrides) {
        String json = JsonUtils.toJsonString(overrides == null ? Map.of() : overrides);
        jdbcTemplate.update("INSERT INTO channel_agent_tool_exec(run_id, tool_call_id, tool_name, user_id, override_fields, status,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE override_fields=IF(status='executed', override_fields, VALUES(override_fields)),"
                        + " updater=VALUES(updater), update_time=NOW()",
                runId, toolCallId, toolName, userId, json, CONFIRMED, userId.toString(), userId.toString(), tenant());
    }

    /** 在事务内锁定一次调用（没有行则先建一行），用于串行化重复执行 */
    public Entry lock(String runId, String toolCallId, String toolName, Long userId) {
        jdbcTemplate.update("INSERT IGNORE INTO channel_agent_tool_exec(run_id, tool_call_id, tool_name, user_id, status,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?)",
                runId, toolCallId, toolName, userId, CONFIRMED, userId.toString(), userId.toString(), tenant());
        List<Entry> rows = jdbcTemplate.query("SELECT user_id, tool_name, status, override_fields, result_text FROM channel_agent_tool_exec"
                        + " WHERE tenant_id=? AND run_id=? AND tool_call_id=? AND deleted=0 FOR UPDATE",
                (rs, index) -> new Entry(rs.getLong("user_id"), rs.getString("tool_name"), rs.getString("status"),
                        parse(rs.getString("override_fields")), rs.getString("result_text")),
                tenant(), runId, toolCallId);
        return rows.get(0);
    }

    public void markExecuted(String runId, String toolCallId, Map<String, Object> input, String result) {
        jdbcTemplate.update("UPDATE channel_agent_tool_exec SET status=?, input_snapshot=?, result_text=?, error_summary=NULL,"
                        + " executed_time=NOW(), update_time=NOW() WHERE tenant_id=? AND run_id=? AND tool_call_id=?",
                EXECUTED, JsonUtils.toJsonString(input), result, tenant(), runId, toolCallId);
    }

    /** 失败记录在业务事务回滚之后单独写入，保证可追溯；已执行的不覆盖 */
    public void markFailed(String runId, String toolCallId, String toolName, Long userId, String error) {
        String summary = StrUtil.maxLength(StrUtil.blankToDefault(error, "执行失败"), 480);
        jdbcTemplate.update("INSERT INTO channel_agent_tool_exec(run_id, tool_call_id, tool_name, user_id, status, error_summary,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE status=IF(status='executed', status, VALUES(status)),"
                        + " error_summary=IF(status='executed', error_summary, VALUES(error_summary)), update_time=NOW()",
                runId, toolCallId, toolName, userId, FAILED, summary, userId.toString(), userId.toString(), tenant());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String json) {
        if (StrUtil.isBlank(json)) {
            return Map.of();
        }
        Map<String, Object> value = JsonUtils.parseObject(json, Map.class);
        return value == null ? Map.of() : new LinkedHashMap<>(value);
    }

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
