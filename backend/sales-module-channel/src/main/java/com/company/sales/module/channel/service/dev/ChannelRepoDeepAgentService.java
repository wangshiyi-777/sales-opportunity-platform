package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.enums.ai.AgentRunStatus;
import com.company.sales.module.agent.service.ai.run.model.AgentRunTokenUsage;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import com.company.sales.module.channel.service.agent.ChannelAgentRunService;
import com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount;
import com.company.sales.module.channel.service.agent.StructuredResultValidator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 仓库深度分析 · 后台智能体编排（融光版）。
 *
 * <p>渠道侧逐模块发起 + 一次汇总，**不在任务线程里阻塞等**：
 * <ul>
 *   <li>{@link #start} / {@link #enqueueOne} 建一条编排记录并发起「划模块」运行；</li>
 *   <li>Job 每轮调 {@link #processQueue}：先推进在跑的（{@link #advance}），再按并发数启动排队的；</li>
 *   <li>每段运行到终态 → 校验结构化结果 → 记用量 → 推进到下一个模块 / 汇总；
 *       不合格在同一会话追问一次；</li>
 *   <li>累计用量超研发设置的单仓库上限就停在当前模块，报告里写明「只看了前 N 个模块」；</li>
 *   <li>每个模块的疑点写进 {@code channel_dev_repo_concern}，页面上的
 *       「确认是问题 / 不是问题 / 转待办」流程直接复用旧表。</li>
 * </ul>
 *
 * <p>状态机（{@code channel_dev_agent_analysis.status}）：
 * {@code queued → running → completed | failed}，另有 {@code paused}（暂停未开跑）、{@code cancelled}（取消）。
 */
@Slf4j
@Service
public class ChannelRepoDeepAgentService {

    /** 仓库类任务的 contextType（工具据此取仓库编号） */
    public static final String CONTEXT_TYPE = "channel_repo_deep";

    private static final String AGENT_PLANNER = "repo_deep_planner";
    private static final String AGENT_MODULE = "repo_deep_module";
    private static final String AGENT_SUMMARY = "repo_deep_summary";

    private static final String STAGE_PLANNING = "planning";
    private static final String STAGE_MODULES = "modules";
    private static final String STAGE_SUMMARY = "summary";
    private static final String STAGE_DONE = "done";

    private static final String STATUS_QUEUED = "queued";
    private static final String STATUS_RUNNING = "running";
    private static final String STATUS_PAUSED = "paused";
    private static final String STATUS_COMPLETED = "completed";
    private static final String STATUS_FAILED = "failed";
    private static final String STATUS_CANCELLED = "cancelled";

    /** 卡在 running 超过这么久（服务重启/线程中断）就判失败，别把队列堵死 */
    private static final int STALE_RUNNING_MINUTES = 30;
    /** 一轮最多推进多少个在跑的编排 */
    private static final int ADVANCE_LIMIT = 200;

    private static final String PLANNER_SCHEMA =
            "{\"type\":\"object\",\"properties\":{\"modules\":{\"type\":\"array\"}},\"required\":[\"modules\"]}";
    private static final String MODULE_SCHEMA =
            "{\"type\":\"object\",\"properties\":{\"module\":{\"type\":\"string\"}},\"required\":[\"module\"]}";
    private static final String SUMMARY_SCHEMA =
            "{\"type\":\"object\",\"properties\":{\"overview\":{\"type\":\"string\"}},\"required\":[\"overview\"]}";

    /** 疑点严重度：模型给 high/medium/low，旧表要 高/中/低 */
    private static final Map<String, String> SEVERITY = Map.of(
            "high", "高", "medium", "中", "low", "低");
    /** evidence 形如「文件:行」或「文件:起-止」，也可能一句话里带好几处（取第一处） */
    private static final Pattern EVIDENCE = Pattern.compile("([^\\s,，;；:]+?):(\\d+)(?:-(\\d+))?");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelAgentRunService runService;
    @Resource
    private ChannelAgentSystemAccount systemAccount;
    @Resource
    private ChannelAgentLlmClient llmClient;
    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private ChannelDevMirrorService mirrorService;
    @Resource
    private ChannelDevRepositoryService repositoryService;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDevRunLogService runLogService;

    // ------------------------------------------------------------------ 队列

    /** 入队：把所有还没深度分析完的仓库写进排队状态（重启不丢） */
    public Map<String, Object> enqueueAll() {
        businessGuard.requirePermission("channel:project-dev:update");
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT r.id FROM channel_dev_repository r"
                        + " WHERE r.tenant_id=? AND r.deleted=0 AND r.archived=b'0' AND r.remote_deleted=b'0'"
                        + " AND r.match_status NOT IN ('ignored','shelved')"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_dev_agent_analysis a"
                        + "   WHERE a.tenant_id=r.tenant_id AND a.repository_id=r.id AND a.deleted=0"
                        + "   AND a.status IN ('queued','running','paused','completed'))"
                        + " ORDER BY r.last_activity_at DESC",
                Long.class, ChannelTenantContext.tenantId());
        int queued = 0;
        for (Long id : ids) {
            enqueue(id);
            queued++;
        }
        if (queued > 0) {
            kick();
        }
        return Map.of("queued", queued, "batchId", "batch-" + System.currentTimeMillis());
    }

    /** 单个入队 */
    public Map<String, Object> enqueueOne(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        enqueue(repositoryId);
        kick();
        return Map.of("queued", 1, "batchId", "one-" + System.currentTimeMillis());
    }

    /** 写（或重置）成排队状态；已在排队/在跑/已完成的会被 SQL 里的条件挡掉 */
    private void enqueue(Long repositoryId) {
        Long tenant = ChannelTenantContext.tenantId();
        jdbcTemplate.update(
                "INSERT INTO channel_dev_agent_analysis"
                        + " (repository_id, status, stage, module_index, retried, started_at,"
                        + "  tenant_id, creator, updater)"
                        + " VALUES (?, ?, ?, 0, b'0', NOW(), ?, 'system', 'system')"
                        + " ON DUPLICATE KEY UPDATE status=VALUES(status), stage=VALUES(stage), module_index=0,"
                        + " retried=b'0', modules_json=NULL, reports_json=NULL, summary_json=NULL,"
                        + " current_run_id=NULL, started_at=NOW(), input_tokens=0, output_tokens=0,"
                        + " unknown_usage_calls=0, error=NULL, updater='system'",
                repositoryId, STATUS_QUEUED, STAGE_PLANNING, tenant);
    }

    /** 队列进度（键名与旧队列保持一致，前端不用改） */
    public Map<String, Object> queueProgress() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("queued", countStatus(tenant, STATUS_QUEUED));
        result.put("running", countStatus(tenant, STATUS_RUNNING));
        result.put("done", countStatus(tenant, STATUS_COMPLETED));
        result.put("failed", countStatus(tenant, STATUS_FAILED));
        result.put("cancelled", countStatus(tenant, STATUS_CANCELLED));
        result.put("paused", countStatus(tenant, STATUS_PAUSED));
        result.put("concurrency", settingService.deepConcurrency());
        result.put("breakerOpen", llmClient.currentModelBlocked());
        return result;
    }

    private long countStatus(Long tenant, String status) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_dev_agent_analysis"
                        + " WHERE tenant_id=? AND deleted=0 AND status=?",
                Long.class, tenant, status);
        return count == null ? 0L : count;
    }

    /** 暂停：还没开跑的标成 paused，不再领取 */
    public int pauseQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        return jdbcTemplate.update("UPDATE channel_dev_agent_analysis SET status=? WHERE tenant_id=?"
                + " AND deleted=0 AND status=?", STATUS_PAUSED, ChannelTenantContext.tenantId(), STATUS_QUEUED);
    }

    /** 继续：paused 改回 queued */
    public int resumeQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        int n = jdbcTemplate.update("UPDATE channel_dev_agent_analysis SET status=? WHERE tenant_id=?"
                + " AND deleted=0 AND status=?", STATUS_QUEUED, ChannelTenantContext.tenantId(), STATUS_PAUSED);
        kick();
        return n;
    }

    /** 取消：还没跑的都不要了 */
    public int cancelQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        return jdbcTemplate.update("UPDATE channel_dev_agent_analysis SET status=? WHERE tenant_id=?"
                        + " AND deleted=0 AND status IN (?,?)",
                STATUS_CANCELLED, ChannelTenantContext.tenantId(), STATUS_QUEUED, STATUS_PAUSED);
    }

    /**
     * Job 每轮调它：先推进在跑的编排，再按并发数把排队的开起来。
     *
     * @return 本轮新开跑的个数
     */
    public int processQueue() {
        Long tenant = ChannelTenantContext.tenantId();
        // 卡死的编排判失败，别把队列堵死
        jdbcTemplate.update("UPDATE channel_dev_agent_analysis SET status=?, current_run_id=NULL,"
                        + " error='服务重启或中断，已停止' WHERE tenant_id=? AND deleted=0 AND status=?"
                        + " AND update_time < DATE_SUB(NOW(), INTERVAL ? MINUTE)",
                STATUS_FAILED, tenant, STATUS_RUNNING, STALE_RUNNING_MINUTES);
        advanceAll(ADVANCE_LIMIT);
        // 熔断（余额不足/密钥失效）时别再开新的，白等超时
        if (llmClient.currentModelBlocked()) {
            return 0;
        }
        int concurrency = Math.max(1, settingService.deepConcurrency());
        int started = 0;
        while (countStatus(tenant, STATUS_RUNNING) < concurrency) {
            List<Map<String, Object>> next = jdbcTemplate.queryForList(
                    "SELECT id, repository_id FROM channel_dev_agent_analysis"
                            + " WHERE tenant_id=? AND deleted=0 AND status=? ORDER BY id LIMIT 1",
                    tenant, STATUS_QUEUED);
            if (next.isEmpty()) {
                break;
            }
            Long rowId = ((Number) next.get(0).get("id")).longValue();
            Long repositoryId = ((Number) next.get(0).get("repository_id")).longValue();
            // 条件更新抢占：抢不到说明别的线程拿了
            int claimed = jdbcTemplate.update(
                    "UPDATE channel_dev_agent_analysis SET status=? WHERE tenant_id=? AND id=? AND status=?",
                    STATUS_RUNNING, tenant, rowId, STATUS_QUEUED);
            if (claimed == 0) {
                continue;
            }
            begin(repositoryId, rowId);
            started++;
        }
        return started;
    }

    /** 入队/继续后立刻踢一下（单线程异步，避免阻塞接口；真正的兜底是 Job） */
    private void kick() {
        Long tenant = ChannelTenantContext.tenantId();
        try {
            kickPool.submit(() -> {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenant);
                try {
                    processQueue();
                } catch (RuntimeException error) {
                    log.warn("[deep-agent][kick 失败：{}]", error.getMessage());
                } finally {
                    com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException rejected) {
            // 队列满：交给定时任务兜底（P1-9）
            log.warn("[deep-agent][kick 队列已满，转由 Job 处理]");
        }
    }

    @org.springframework.beans.factory.annotation.Qualifier("channelDevAgentKickExecutor")
    @Resource
    private org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor kickPool;

    /** 成本预估（不跑）：跑过就用上次划出的模块数，没跑过按经验值 */
    public Map<String, Object> estimate(Long repositoryId) {
        List<Map<String, Object>> modules = modules(load(repositoryId));
        boolean known = !modules.isEmpty();
        int count = known ? modules.size() : 8;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modules", count);
        // 调优后实测：单模块 ≈3.6 万 token 输入，划模块 ≈2 万
        result.put("estimatedTokens", count * 36_000L + 20_000L);
        result.put("estimatedMinutes", Math.max(1, count * 2));
        result.put("tokenLimit", settingService.deepTokenLimit());
        result.put("moduleNames", modules.stream().map(m -> String.valueOf(m.get("name"))).toList());
        result.put("estimated", !known);
        return result;
    }

    // ------------------------------------------------------------------ 运行

    /** 立即开始（页面上的「深度分析」按钮）；返回 false 表示系统账号没配或已在跑 */
    public boolean start(Long repositoryId) {
        if (!systemAccount.isConfigured()) {
            log.info("[deep-agent][未配置后台智能体系统账号，跳过：repositoryId={}]", repositoryId);
            return false;
        }
        Map<String, Object> row = load(repositoryId);
        if (row != null && STATUS_RUNNING.equals(String.valueOf(row.get("status")))) {
            log.info("[deep-agent][该仓库已有在跑的深度分析，跳过：repositoryId={}]", repositoryId);
            return false;
        }
        enqueue(repositoryId);
        Long rowId = ((Number) load(repositoryId).get("id")).longValue();
        jdbcTemplate.update("UPDATE channel_dev_agent_analysis SET status=? WHERE tenant_id=? AND id=?",
                STATUS_RUNNING, ChannelTenantContext.tenantId(), rowId);
        begin(repositoryId, rowId);
        return true;
    }

    /** 开跑前重置记录、清掉上一次的疑点，然后发起「划模块」 */
    private void begin(Long repositoryId, Long analysisId) {
        update(repositoryId, "status=?, stage=?, module_index=0, retried=b'0',"
                        + " modules_json=NULL, reports_json=NULL, summary_json=NULL, current_run_id=NULL,"
                        + " started_at=NOW(), input_tokens=0, output_tokens=0, unknown_usage_calls=0, error=NULL",
                STATUS_RUNNING, STAGE_PLANNING);
        if (analysisId != null) {
            jdbcTemplate.update("DELETE FROM channel_dev_repo_concern WHERE tenant_id=? AND analysis_id=?",
                    ChannelTenantContext.tenantId(), analysisId);
        }
        ensureMirror(repositoryId);
        launchPlanner(repositoryId);
    }

    /**
     * 深度分析要靠本地副本跑侦察（repo_scan）与代码检索（repo_grep）：没有就先克隆一个。
     *
     * <p>没挂项目的仓库不会被副本 Job 排进克隆队列（它只克隆已挂项目 / 内部项目），
     * 所以「对一个未匹配的仓库跑深度分析」以前拿不到副本，侦察与检索整段失效。
     * 克隆失败不挡分析——读文件还能走接口。
     */
    private void ensureMirror(Long repositoryId) {
        DevRepositoryDO repository = repositoryService.getForSystem(repositoryId);
        if (repository == null || mirrorService.hasMirror(repository)) {
            return;
        }
        try {
            if (mirrorService.clone(repository)) {
                log.info("[deep-agent][已为深度分析克隆本地副本：repositoryId={}]", repositoryId);
            }
        } catch (RuntimeException error) {
            log.warn("[deep-agent][克隆本地副本失败，继续分析：repositoryId={} {}", repositoryId,
                    error.getMessage());
        }
    }

    /** 推进一轮：当前运行到终态就校验、记用量、进下一阶段；没到终态什么都不做 */
    public void advance(Long repositoryId) {
        Map<String, Object> row = load(repositoryId);
        if (row == null || !STATUS_RUNNING.equals(String.valueOf(row.get("status")))) {
            return;
        }
        String stage = String.valueOf(row.get("stage"));
        if (STAGE_DONE.equals(stage)) {
            return;
        }
        String runId = row.get("current_run_id") == null ? null : String.valueOf(row.get("current_run_id"));
        if (StrUtil.isBlank(runId)) {
            launchNext(repositoryId, row);
            return;
        }
        Optional<AgentRun> terminal = runService.terminal(runId);
        if (terminal.isEmpty()) {
            return;
        }
        accumulate(repositoryId, runId);

        AgentRun run = terminal.get();
        if (!AgentRunStatus.COMPLETED.name().equals(run.getStatus())) {
            fail(repositoryId, "运行未完成：" + StrUtil.blankToDefault(run.getErrorMessage(), run.getStatus()));
            return;
        }
        StructuredResultValidator.Outcome outcome = runService.readStructured(runId, schemaFor(stage));
        if (!outcome.valid()) {
            if (!Boolean.TRUE.equals(row.get("retried"))) {
                retry(repositoryId, row, runId, stage, outcome.error());
            } else {
                fail(repositoryId, "追问一次后仍不合格：" + outcome.error());
            }
            return;
        }
        consume(repositoryId, stage, outcome.json());
    }

    /** 把所有在跑的编排推进一步 */
    public int advanceAll(int limit) {
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT repository_id FROM channel_dev_agent_analysis"
                        + " WHERE tenant_id=? AND deleted=0 AND status=? ORDER BY id LIMIT ?",
                tenant, STATUS_RUNNING, limit);
        int advanced = 0;
        for (Map<String, Object> row : rows) {
            advance(((Number) row.get("repository_id")).longValue());
            advanced++;
        }
        return advanced;
    }

    public Map<String, Object> status(Long repositoryId) {
        return load(repositoryId);
    }

    /**
     * 这次深度分析跑过的各段运行（划模块 / 每个模块 / 汇总），按时间排。
     *
     * <p>给「AI 是怎么分析的」用：每段具体读了哪个文件的哪几行，由
     * {@code GET /channel/ai-run/agent-run/steps?runId=} 单独取（事件表里存着工具入参）。
     */
    public List<Map<String, Object>> runs(Long repositoryId) {
        String exact = ChannelAgentRunService.conversationId(CONTEXT_TYPE, repositoryId);
        // 同一个仓库反复分析时会话前缀相同，用 started_at 把范围卡到「本次」
        Object startedAt = jdbcTemplate.queryForList(
                "SELECT started_at FROM channel_dev_agent_analysis"
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0",
                ChannelTenantContext.tenantId(), repositoryId)
                .stream().findFirst().map(row -> row.get("started_at")).orElse(null);
        StringBuilder sql = new StringBuilder(
                "SELECT run_id, conversation_id, agent_type, status, error_message,"
                        + " create_time, TIMESTAMPDIFF(SECOND, started_at, finished_at) duration_seconds"
                        + " FROM afv_agent_run"
                        + " WHERE (conversation_id = ? OR conversation_id LIKE ?)");
        List<Object> args = new ArrayList<>(List.of(exact, exact + "-%"));
        if (startedAt != null) {
            sql.append(" AND create_time >= ?");
            args.add(startedAt);
        }
        sql.append(" ORDER BY create_time");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> row : rows) {
            AgentRunTokenUsage usage = runService.tokens(String.valueOf(row.get("run_id")));
            row.put("inputTokens", usage.getInputTokens());
            row.put("outputTokens", usage.getOutputTokens());
            row.put("unknownUsageCalls", usage.getUnknownCount());
        }
        return rows;
    }

    // ------------------------------------------------------------------ 报告

    /**
     * 深度报告：模块 + 系统报告 + 疑点。
     *
     * <p>响应形状与旧链路**保持一致**（{@code report} 是 JSON 文本、{@code modules}、{@code concerns}），
     * 页面上的渲染与疑点流转不用改；只是数据来自新的编排表。
     */
    public Map<String, Object> report(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> row = load(repositoryId);
        if (row == null) {
            return result;
        }
        Long analysisId = ((Number) row.get("id")).longValue();
        result.put("report", systemReport(row));
        result.put("oneLine", oneLine(row));
        result.put("finishedAt", row.get("update_time"));
        result.put("modules", reportModules(row));
        result.put("concerns", concerns(analysisId));
        // 编排状态：页面顶部的按钮与进度要用
        result.put("status", row.get("status"));
        result.put("stage", row.get("stage"));
        result.put("error", row.get("error"));
        result.put("inputTokens", row.get("input_tokens"));
        result.put("outputTokens", row.get("output_tokens"));
        return result;
    }

    /** 把汇总（overview / crossRules）套进旧形状：前端读的是 positioning / landscape / flows */
    private String systemReport(Map<String, Object> row) {
        Object raw = row.get("summary_json");
        Map<String, Object> summary = raw == null
                ? Map.of()
                : JsonUtils.parseObject(String.valueOf(raw), Map.class);
        Map<String, Object> shaped = new LinkedHashMap<>();
        shaped.put("positioning", summary.get("overview"));
        List<String> landscape = new ArrayList<>();
        Object crossRules = summary.get("crossRules");
        if (crossRules instanceof List<?> rules) {
            for (Object rule : rules) {
                if (rule instanceof Map<?, ?> map && map.get("rule") != null) {
                    landscape.add(String.valueOf(map.get("rule")));
                }
            }
        }
        shaped.put("landscape", String.join("\n", landscape));
        shaped.put("flows", List.of());
        return JsonUtils.toJsonString(shaped);
    }

    /** 一句话概述：优先用汇总的 overview */
    private String oneLine(Map<String, Object> row) {
        Object raw = row.get("summary_json");
        if (raw != null) {
            Map<String, Object> summary = JsonUtils.parseObject(String.valueOf(raw), Map.class);
            Object overview = summary.get("overview");
            if (overview != null && StrUtil.isNotBlank(String.valueOf(overview))) {
                return StrUtil.maxLength(String.valueOf(overview), 200);
            }
        }
        return null;
    }

    /** 模块列表：划出的模块 + 对应的报告（旧页面按这个渲染） */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<Map<String, Object>> reportModules(Map<String, Object> row) {
        List<Map<String, Object>> modules = modules(row);
        Map<Integer, Object> byIndex = new LinkedHashMap<>();
        Object raw = row.get("reports_json");
        if (raw != null) {
            try {
                for (Object item : JsonUtils.parseArray(String.valueOf(raw), Map.class)) {
                    Map<String, Object> entry = (Map<String, Object>) item;
                    Object index = entry.get("index");
                    if (index instanceof Number number) {
                        byIndex.put(number.intValue(), entry.get("report"));
                    }
                }
            } catch (RuntimeException ignore) {
                // 报告没写完就退出（token 上限/失败）也会走到这里，按缺报告处理
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (int index = 0; index < modules.size(); index++) {
            Map<String, Object> module = modules.get(index);
            Object report = byIndex.get(index);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", index);
            item.put("module_key", module.get("name"));
            item.put("module_name", module.get("name"));
            item.put("file_count", module.get("paths") instanceof List<?> paths ? paths.size() : 0);
            item.put("report", report == null ? null : JsonUtils.toJsonString(report));
            item.put("status", report == null ? "pending" : STATUS_COMPLETED);
            result.add(item);
        }
        return result;
    }

    /** 疑点：与旧链路同一张表，所以「确认/不是问题/转待办」直接可用 */
    private List<Map<String, Object>> concerns(Long analysisId) {
        boolean canViewCode = businessGuard.hasPermission("channel:dev-code:view");
        List<Map<String, Object>> concerns = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, module_key, level, title, evidence, snippet, status, feedback"
                        + " FROM channel_dev_repo_concern WHERE tenant_id=? AND analysis_id=?"
                        + " ORDER BY FIELD(level,'高','中','低'), id",
                ChannelTenantContext.tenantId(), analysisId)) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            if (!canViewCode) {
                item.put("snippet", null);
            } else if (item.get("snippet") != null) {
                // 兜底：历史疑点片段可能是打码规则接入前落库的原文，读时按 evidence 里的路径再打一次码。
                item.put("snippet", ChannelDevBrowseService.maskLine(
                        evidencePath(String.valueOf(row.get("evidence"))), String.valueOf(item.get("snippet"))));
            }
            concerns.add(item);
        }
        return concerns;
    }

    // ------------------------------------------------------------------ 疑点流转

    /** 处理疑点：确认是问题 / 不是问题 / 转待办 / 打回待处理 */
    public void handleConcern(Long concernId, String status, String feedback) {
        businessGuard.requirePermission("channel:project-dev:update");
        if (!List.of("confirmed", "dismissed", "open", "converted").contains(status)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "状态不支持");
        }
        List<Map<String, Object>> before = jdbcTemplate.queryForList(
                "SELECT repository_id, level, title, evidence, status FROM channel_dev_repo_concern"
                        + " WHERE tenant_id=? AND id=?",
                ChannelTenantContext.tenantId(), concernId);
        jdbcTemplate.update(
                "UPDATE channel_dev_repo_concern SET status=?, feedback=?, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                status, StrUtil.maxLength(feedback, 1000), String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), concernId);
        if (!before.isEmpty()) {
            Map<String, Object> row = before.get(0);
            runLogService.op("handle_concern")
                    .target("repository", row.get("repository_id") == null ? null
                            : ((Number) row.get("repository_id")).longValue(), null)
                    .target("concern", concernId, String.valueOf(row.get("title")))
                    .content("依据", String.valueOf(row.get("evidence")))
                    .change(String.valueOf(row.get("title")), "疑点状态",
                            CONCERN_STATUS_LABEL.getOrDefault(status, status),
                            CONCERN_STATUS_LABEL.getOrDefault(String.valueOf(row.get("status")), "待处理"))
                    .success("处理疑点：" + CONCERN_STATUS_LABEL.getOrDefault(status, status));
        }
    }

    private static final Map<String, String> CONCERN_STATUS_LABEL = Map.of(
            "confirmed", "确认是问题", "dismissed", "不是问题",
            "converted", "已转待办", "open", "待处理");

    // ------------------------------------------------------------------ 内部

    private void launchPlanner(Long repositoryId) {
        launchNext(repositoryId, load(repositoryId));
    }

    private void launchNext(Long repositoryId, Map<String, Object> row) {
        if (row == null) {
            return;
        }
        String stage = String.valueOf(row.get("stage"));
        switch (stage) {
            case STAGE_PLANNING -> startRun(repositoryId, AGENT_PLANNER, "planner",
                    "请为这个仓库划出业务模块清单。");
            case STAGE_MODULES -> {
                List<Map<String, Object>> modules = modules(row);
                int index = intValue(row.get("module_index"));
                if (index >= modules.size()) {
                    update(repositoryId, "stage=?", STAGE_SUMMARY);
                    startRun(repositoryId, AGENT_SUMMARY, "summary", summaryMessage(row));
                } else {
                    startRun(repositoryId, AGENT_MODULE, moduleScope(index), moduleMessage(modules.get(index)));
                }
            }
            case STAGE_SUMMARY -> startRun(repositoryId, AGENT_SUMMARY, "summary", summaryMessage(row));
            default -> {
                // done/failed：什么都不做
            }
        }
    }

    /**
     * 每段用独立会话：划模块 / 每个模块 / 汇总各自一段。
     *
     * <p>深度分析是「一个模块一次运行」，若共用会话，历史会逐模块累积、越跑越贵。
     */
    private static String moduleScope(int index) {
        return "module-" + index;
    }

    private void startRun(Long repositoryId, String agentType, String scope, String message) {
        String runId = runService.start(
                CONTEXT_TYPE, repositoryId, agentType, scope,
                "深度分析 · 仓库 " + repositoryId, message);
        update(repositoryId, "current_run_id=?, retried=b'0'", runId);
    }

    private void retry(Long repositoryId, Map<String, Object> row, String previousRunId, String stage, String error) {
        String runId = runService.start(
                CONTEXT_TYPE, repositoryId, agentTypeFor(stage), scopeFor(row, stage),
                "深度分析 · 仓库 " + repositoryId + "（重交）",
                StructuredResultValidator.retryMessage(error, schemaFor(stage)));
        update(repositoryId, "current_run_id=?, retried=b'1'", runId);
        log.info("[deep-agent][结果不合格，追问一次：repositoryId={}, stage={}, error={}]",
                repositoryId, stage, error);
    }

    /** 重交要落回**同一段会话**（这样才能带着上一次的上下文追问） */
    private String scopeFor(Map<String, Object> row, String stage) {
        return STAGE_MODULES.equals(stage) ? moduleScope(intValue(row.get("module_index"))) : stage;
    }

    private void accumulate(Long repositoryId, String runId) {
        AgentRunTokenUsage usage = runService.tokens(runId);
        jdbcTemplate.update(
                "UPDATE channel_dev_agent_analysis SET input_tokens = input_tokens + ?,"
                        + " output_tokens = output_tokens + ?, unknown_usage_calls = unknown_usage_calls + ?"
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0",
                usage.getInputTokens(), usage.getOutputTokens(), usage.getUnknownCount(),
                ChannelTenantContext.tenantId(), repositoryId);
    }

    private void consume(Long repositoryId, String stage, JsonNode json) {
        switch (stage) {
            case STAGE_PLANNING -> {
                List<Map<String, Object>> modules = new ArrayList<>();
                for (JsonNode module : json.path("modules")) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("name", module.path("name").asText(""));
                    row.put("responsibility", module.path("responsibility").asText(""));
                    // 候选文件要留下来：模块智能体靠它少翻几轮（每轮都会把历史重发一次）
                    row.put("paths", JsonUtils.parseObject(module.path("paths").toString(), Object.class));
                    modules.add(row);
                }
                update(repositoryId, "modules_json=?, stage=?, module_index=0, current_run_id=NULL",
                        JsonUtils.toJsonString(modules), STAGE_MODULES);
            }
            case STAGE_MODULES -> {
                Map<String, Object> row = load(repositoryId);
                int index = intValue(row.get("module_index"));
                appendReport(repositoryId, row, index, json);
                saveConcerns(row, index, json);
                update(repositoryId, "module_index=?, current_run_id=NULL", index + 1);
            }
            case STAGE_SUMMARY -> {
                appendSummary(repositoryId, json);
                update(repositoryId, "stage=?, status=?, current_run_id=NULL", STAGE_DONE, STATUS_COMPLETED);
                return;
            }
            default -> {
                return;
            }
        }
        // 用量门控：超上限就不再往下读模块，但**仍然走一次汇总**——
        // 不然大仓库永远出不了「系统定位/业务全景」，只剩一堆模块报告
        Map<String, Object> row = load(repositoryId);
        long tokens = longValue(row.get("input_tokens")) + longValue(row.get("output_tokens"));
        if (tokens >= settingService.deepTokenLimit()) {
            int done = intValue(row.get("module_index"));
            int total = modules(row).size();
            update(repositoryId, "stage=?, current_run_id=NULL, error=?",
                    STAGE_SUMMARY,
                    "今日额度或单仓库 token 上限已到，只看了前 " + Math.min(done, total) + " / " + total + " 个模块");
            log.info("[deep-agent][token 上限，收尾汇总：repositoryId={}, done={}/{}]",
                    repositoryId, done, total);
            launchNext(repositoryId, load(repositoryId));
            return;
        }
        launchNext(repositoryId, load(repositoryId));
    }

    private void fail(Long repositoryId, String error) {
        update(repositoryId, "status=?, current_run_id=NULL, error=?",
                STATUS_FAILED, StrUtil.maxLength(error, 1000));
        log.warn("[deep-agent][失败：repositoryId={}, {}]", repositoryId, error);
    }

    private String moduleMessage(Map<String, Object> module) {
        StringBuilder message = new StringBuilder("只分析这一个模块：\n名称：").append(module.get("name"))
                .append("\n职责：").append(StrUtil.blankToDefault(String.valueOf(module.get("responsibility")), "—"));
        Object paths = module.get("paths");
        if (paths instanceof List<?> list && !list.isEmpty()) {
            message.append("\n候选文件（优先从这里读，可再自行补充）：").append(list);
        }
        message.append("\n请按 schema 交出这个模块的报告。");
        return message.toString();
    }

    private String summaryMessage(Map<String, Object> row) {
        return "各模块报告如下，请汇总成系统报告：\n" + String.valueOf(row.get("reports_json"));
    }

    private String schemaFor(String stage) {
        return switch (stage) {
            case STAGE_PLANNING -> PLANNER_SCHEMA;
            case STAGE_MODULES -> MODULE_SCHEMA;
            default -> SUMMARY_SCHEMA;
        };
    }

    private String agentTypeFor(String stage) {
        return switch (stage) {
            case STAGE_PLANNING -> AGENT_PLANNER;
            case STAGE_MODULES -> AGENT_MODULE;
            default -> AGENT_SUMMARY;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<Map<String, Object>> modules(Map<String, Object> row) {
        Object raw = row == null ? null : row.get("modules_json");
        if (raw == null) {
            return List.of();
        }
        try {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Map item : JsonUtils.parseArray(String.valueOf(raw), Map.class)) {
                result.add(item);
            }
            return result;
        } catch (RuntimeException invalid) {
            return List.of();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void appendReport(Long repositoryId, Map<String, Object> row, int index, JsonNode json) {
        List<Map<String, Object>> reports = new ArrayList<>();
        Object raw = row.get("reports_json");
        if (raw != null) {
            try {
                for (Map item : JsonUtils.parseArray(String.valueOf(raw), Map.class)) {
                    reports.add(item);
                }
            } catch (RuntimeException ignore) {
                reports = new ArrayList<>();
            }
        }
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("index", index);
        report.put("report", JsonUtils.parseObject(json.toString(), Object.class));
        reports.add(report);
        jdbcTemplate.update(
                "UPDATE channel_dev_agent_analysis SET reports_json=?"
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0",
                JsonUtils.toJsonString(reports), ChannelTenantContext.tenantId(), repositoryId);
    }

    /** 汇总写**单独一列**：以前是覆盖 reports_json，汇总一完成模块报告就没了 */
    private void appendSummary(Long repositoryId, JsonNode json) {
        jdbcTemplate.update(
                "UPDATE channel_dev_agent_analysis SET summary_json=?"
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0",
                JsonUtils.toJsonString(JsonUtils.parseObject(json.toString(), Object.class)),
                ChannelTenantContext.tenantId(), repositoryId);
    }

    /** 把这一模块的疑点写进疑点表，页面上的流转直接复用 */
    private void saveConcerns(Map<String, Object> row, int index, JsonNode json) {
        JsonNode concerns = json.path("concerns");
        if (!concerns.isArray() || concerns.isEmpty()) {
            return;
        }
        List<Map<String, Object>> modules = modules(row);
        String moduleName = index < modules.size() ? String.valueOf(modules.get(index).get("name")) : null;
        Long analysisId = row.get("id") == null ? null : ((Number) row.get("id")).longValue();
        DevRepositoryDO repository = repositoryDO(longValue(row.get("repository_id")));
        String ref = repository == null ? null : mirrorService.resolveRef(repository);
        for (JsonNode concern : concerns) {
            // 标题与依据都是模型自由文本，可能很长：按 800 截断（列是 varchar(1000)），
            // 以前截 500 仍然被 MySQL 拒（码点与 UTF-16 长度口径不同，实际会略超），整轮推进就抛异常卡住。
            String evidence = StrUtil.maxLength(concern.path("evidence").asText(""), 800);
            String title = StrUtil.maxLength(StrUtil.blankToDefault(concern.path("concern").asText(""), "疑点"), 800);
            try {
                jdbcTemplate.update(
                        "INSERT INTO channel_dev_repo_concern(repository_id, analysis_id, module_key, level,"
                                + " title, evidence, snippet, status, tenant_id)"
                                + " VALUES(?,?,?,?,?,?,?, 'open', ?)",
                        longValue(row.get("repository_id")), analysisId, moduleName,
                        SEVERITY.getOrDefault(concern.path("severity").asText(""), "中"),
                        title,
                        evidence,
                        repository == null ? null : snippetOf(repository, ref, evidence),
                        ChannelTenantContext.tenantId());
            } catch (org.springframework.dao.DataAccessException error) {
                log.warn("[deep-agent][写疑点失败 title={} evidence={} module={}]",
                        title.length(), evidence.length(), moduleName == null ? -1 : moduleName.length());
                throw error;
            }
        }
    }

    /** 从 evidence（形如 {@code path:12-15}）里取文件路径，取不到返回空串 */
    private static String evidencePath(String evidence) {
        Matcher matcher = EVIDENCE.matcher(StrUtil.blankToDefault(evidence, ""));
        return matcher.find() ? matcher.group(1) : "";
    }

    /** 疑点下面附上那几行代码原文，前端直接展示（读不到就不附） */
    private String snippetOf(DevRepositoryDO repository, String ref, String evidence) {
        try {
            Matcher matcher = EVIDENCE.matcher(StrUtil.blankToDefault(evidence, ""));
            if (!matcher.find() || matcher.group(2) == null) {
                return null;
            }
            String path = matcher.group(1);
            int start = Integer.parseInt(matcher.group(2));
            int end = matcher.group(3) == null ? start : Integer.parseInt(matcher.group(3));
            String content = mirrorService.fileContent(repository, ref, path);
            if (content == null) {
                return null;
            }
            String[] lines = content.split("\n");
            StringBuilder out = new StringBuilder();
            for (int index = Math.max(0, start - 3); index < Math.min(lines.length, end + 3); index++) {
                out.append(index + 1).append(": ").append(lines[index]).append('\n');
            }
            // 疑点片段会落库并在「读深度报告」里回给模型/前端：与 repo_read/repo_grep 共用同一套打码，
            // 敏感文件（.env / *.key / application-prod*…）整段换成提示，其余按内容特征打码。
            return ChannelDevBrowseService.maskLine(path, StrUtil.maxLength(out.toString(), 2000));
        } catch (RuntimeException ignore) {
            return null;
        }
    }

    private DevRepositoryDO repositoryDO(Long repositoryId) {
        try {
            List<DevRepositoryDO> rows = jdbcTemplate.query(
                    "SELECT * FROM channel_dev_repository WHERE tenant_id=? AND id=? AND deleted=0",
                    new BeanPropertyRowMapper<>(DevRepositoryDO.class),
                    ChannelTenantContext.tenantId(), repositoryId);
            return rows.isEmpty() ? null : rows.get(0);
        } catch (RuntimeException ignore) {
            return null;
        }
    }

    private Map<String, Object> load(Long repositoryId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM channel_dev_agent_analysis"
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0 ORDER BY id DESC LIMIT 1",
                ChannelTenantContext.tenantId(), repositoryId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void update(Long repositoryId, String setClause, Object... args) {
        Object[] all = new Object[args.length + 2];
        System.arraycopy(args, 0, all, 0, args.length);
        all[args.length] = ChannelTenantContext.tenantId();
        all[args.length + 1] = repositoryId;
        jdbcTemplate.update(
                "UPDATE channel_dev_agent_analysis SET " + setClause
                        + " WHERE tenant_id=? AND repository_id=? AND deleted=0",
                all);
    }

    private static int intValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static long longValue(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
