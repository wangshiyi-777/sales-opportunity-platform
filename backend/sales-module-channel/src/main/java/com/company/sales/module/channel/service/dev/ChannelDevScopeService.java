package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对照合同范围：方案功能清单逐条比对仓库的深度报告，标出已实现 / 部分 / 没看到 / 超范围。
 *
 * <p>仓库挂了项目、且项目对应的商机有方案功能清单时，深度分析完成后自动跑一次。
 */
@Slf4j
@Service
public class ChannelDevScopeService {

    private static final String PROMPT_VERSION = "repo-scope-v1";
    /** 一次最多比对多少条清单项 */
    private static final int MAX_ITEMS = 120;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private ChannelAgentLlmClient llmClient;
    @Resource
    private DevAiRunRecorder aiRunRecorder;
    @Resource
    private ChannelDevRunLogService runLogService;

    /** 某个项目的对照结果（含汇总） */
    public Map<String, Object> report(Long projectId) {
        businessGuard.requirePermission("channel:project-dev:query");
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id, repository_id, item_no, module_name,"
                + " item_name, status, evidence, note FROM channel_dev_scope_check WHERE tenant_id=? AND project_id=?"
                + " AND deleted=0 ORDER BY item_no, id", tenant, projectId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", rows);
        Map<String, Long> summary = new LinkedHashMap<>();
        for (String status : List.of("implemented", "partial", "missing", "extra")) {
            summary.put(status, rows.stream().filter((row) -> status.equals(row.get("status"))).count());
        }
        result.put("summary", summary);
        return result;
    }

    /** 跑一次对照（项目维度）：把所有挂了项目的仓库深度报告与方案清单比一遍 */
    public int run(Long projectId) {
        businessGuard.requirePermission("channel:project-dev:update");
        return runInternal(projectId);
    }

    /** 后台调用（Job / 深度分析完成后自动跑）：不做权限检查 */
    public int runInternal(Long projectId) {
        Long tenant = ChannelTenantContext.tenantId();
        // 项目 → 商机 → 最新方案版本 → 功能清单
        List<Map<String, Object>> project = jdbcTemplate.queryForList("SELECT opportunity_id FROM channel_project"
                + " WHERE tenant_id=? AND id=? AND deleted=0", tenant, projectId);
        if (project.isEmpty() || project.get(0).get("opportunity_id") == null) {
            return 0;
        }
        Long opportunityId = ((Number) project.get(0).get("opportunity_id")).longValue();
        // 只用「已确认」的方案版本：草稿不拿来对照
        List<Map<String, Object>> versions = jdbcTemplate.queryForList("SELECT id, title FROM channel_solution_version"
                + " WHERE tenant_id=? AND opportunity_id=? AND deleted=0 AND status='confirmed'"
                + " ORDER BY version_no DESC LIMIT 1", tenant, opportunityId);
        if (versions.isEmpty()) {
            return 0;
        }
        Long solutionVersionId = ((Number) versions.get(0).get("id")).longValue();
        List<Map<String, Object>> items = jdbcTemplate.queryForList("SELECT item_no, module_name, name, description,"
                + " acceptance_criteria FROM channel_solution_item WHERE tenant_id=? AND solution_version_id=?"
                + " AND deleted=0 ORDER BY item_no LIMIT ?", tenant, solutionVersionId, MAX_ITEMS);
        if (items.isEmpty()) {
            return 0;
        }
        if (settingService.overBudget()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "今日 AI 额度已用完，顺延到明天");
        }
        // 该项目的仓库深度报告
        List<Map<String, Object>> repositories = jdbcTemplate.queryForList("SELECT r.id, r.name, a.id analysis_id,"
                + " a.report FROM channel_dev_repository r JOIN channel_dev_repo_analysis a ON a.repository_id=r.id"
                + "   AND a.tenant_id=r.tenant_id AND a.deleted=0 AND a.level='deep' AND a.status='completed'"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.project_id=?", tenant, projectId);
        if (repositories.isEmpty()) {
            return 0;
        }
        ChannelDevRunLogService.DevLog log = runLogService.op("scope_check")
                .target("project", projectId, null)
                .content("清单项", items.size() + " 条")
                .content("仓库", repositories.size() + " 个");
        int saved = 0;
        for (Map<String, Object> repository : repositories) {
            StringBuilder text = new StringBuilder("方案功能清单：\n");
            for (Map<String, Object> item : items) {
                text.append("- #").append(item.get("item_no")).append(" [").append(item.get("module_name"))
                        .append("] ").append(item.get("name"))
                        .append(StrUtil.isBlank((String) item.get("description")) ? ""
                                : "：" + StrUtil.maxLength((String) item.get("description"), 200))
                        .append("\n");
            }
            text.append("\n代码仓库的深度报告：\n")
                    .append(StrUtil.maxLength(String.valueOf(repository.get("report")), 60000));
            com.company.sales.module.agent.service.ai.guard.AfvAiGuard.setContext(
                    new com.company.sales.module.agent.service.ai.guard.AfvAiGuard.CallContext(
                            "scope_check", "repository", repository.get("id") == null ? null
                                    : ((Number) repository.get("id")).longValue(),
                            String.valueOf(repository.get("name"))));
            ChannelAgentLlmClient.JsonCall<ScopeResult> call;
            try {
                call = llmClient.callForJson(prompt(), text.toString(), ScopeResult.class,
                        ChannelAgentLlmClient.BACKGROUND_TIMEOUT_SECONDS);
            } finally {
                com.company.sales.module.agent.service.ai.guard.AfvAiGuard.clearContext();
            }
            if (call.llm() != null) {
                aiRunRecorder.record("scope_check", null, call.llm().modelId(), PROMPT_VERSION,
                        Map.of("repositoryId", repository.get("id"), "projectId", projectId),
                        StrUtil.maxLength(JsonUtils.toJsonString(call.value()), 20000), "succeeded", null,
                        call.llm().inputTokens() == null ? 0 : call.llm().inputTokens(),
                        call.llm().outputTokens() == null ? 0 : call.llm().outputTokens(),
                        0L, StrUtil.maxLength(text.toString(), 120000));
            }
            if (call.value() == null || call.value().items() == null) {
                // 失败就保留上次结果，只记一条
                log.content("对照失败（保留上次结果）", repository.get("name"));
                continue;
            }
            // 成功才清这个仓库的旧结果，避免模型失败时把上次结果删空
            jdbcTemplate.update("UPDATE channel_dev_scope_check SET deleted=b'1' WHERE tenant_id=? AND project_id=?"
                    + " AND repository_id=?", tenant, projectId, repository.get("id"));
            for (Map<String, Object> row : call.value().items()) {
                jdbcTemplate.update("INSERT INTO channel_dev_scope_check(repository_id, project_id, analysis_id,"
                                + " solution_version_id, item_no, module_name, item_name, status, evidence, note, tenant_id)"
                                + " VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                        repository.get("id"), projectId, repository.get("analysis_id"), solutionVersionId,
                        row.get("itemNo") == null ? null : ((Number) row.get("itemNo")).intValue(),
                        StrUtil.maxLength(String.valueOf(row.getOrDefault("moduleName", "")), 200),
                        StrUtil.maxLength(String.valueOf(row.getOrDefault("itemName", "未命名")), 500),
                        normalize(String.valueOf(row.getOrDefault("status", "missing"))),
                        StrUtil.maxLength(String.valueOf(row.getOrDefault("evidence", "")), 500),
                        StrUtil.maxLength(String.valueOf(row.getOrDefault("note", "")), 1000),
                        tenant);
                saved++;
            }
            // 超出清单范围的功能
            for (String extra : call.value().extra() == null ? List.<String>of() : call.value().extra()) {
                jdbcTemplate.update("INSERT INTO channel_dev_scope_check(repository_id, project_id, analysis_id,"
                                + " solution_version_id, item_name, status, note, tenant_id)"
                                + " VALUES(?,?,?,?,?, 'extra', ?, ?)",
                        repository.get("id"), projectId, repository.get("analysis_id"), solutionVersionId,
                        StrUtil.maxLength(extra, 500), "代码里有、清单里没有", tenant);
                saved++;
            }
        }
        log.success("对照完成，共 " + saved + " 条");
        return saved;
    }

    private static String normalize(String status) {
        return switch (StrUtil.blankToDefault(status, "").trim()) {
            case "implemented", "已实现" -> "implemented";
            case "partial", "部分", "部分实现" -> "partial";
            case "extra", "超范围" -> "extra";
            default -> "missing";
        };
    }

    /** 深度分析完成后自动跑（挂了项目的仓库） */
    public void runForRepository(DevRepositoryDO repository) {
        if (repository.getProjectId() == null) {
            return;
        }
        try {
            run(repository.getProjectId());
        } catch (RuntimeException error) {
            log.warn("[runForRepository][对照失败：{}]", error.getMessage());
        }
    }

    private String prompt() {
        return "你把代码仓库的深度报告和方案功能清单逐条比对。只输出 JSON："
                + "{\"items\":[{\"itemNo\":编号,\"moduleName\":\"\",\"itemName\":\"\","
                + "\"status\":\"implemented 或 partial 或 missing\",\"evidence\":\"文件:行或模块\",\"note\":\"说明\"}],"
                + "\"extra\":[\"代码里有、清单里没有的功能\"]}。"
                + "1. 每条清单项都要有一条结果；2. 已实现要附依据；部分实现说明缺什么；"
                + "没看到要说明搜过哪里；3. 只根据我给的内容判断，不要编造。";
    }

    public record ScopeResult(List<Map<String, Object>> items, List<String> extra) {
    }
}
