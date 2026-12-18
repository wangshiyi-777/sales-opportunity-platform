package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRunLogPageReqVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRunLogDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRunLogMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 研发运行记录：每一次运行（同步 / 分析 / 推荐 / 审查 / 挂项目）都留一条，长任务有进度。
 *
 * @author 渠道经营平台
 */
@Slf4j
@Service
public class ChannelDevRunLogService {

    @Resource private DevRunLogMapper runLogMapper;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;

    /** 例行任务：定时拉取代码 / 同步仓库目录（catalog_sync）/ 同步提交（commit_sync），成功的这些记录默认折叠 */
    private static final List<String> ROUTINE_TYPES = List.of("catalog_sync", "commit_sync", "pull_code");

    /** 开始一次运行（子记录：带上批次编号，明细页才能看到这一轮做了哪些） */
    public Long start(String type, String triggerType, Long repositoryId, Long changeRequestId, Integer total,
                      Long parentId) {
        DevRunLogDO log = DevRunLogDO.builder().type(type).triggerType(triggerType)
                .operator(businessGuard.actorOrSystem()).repositoryId(repositoryId).changeRequestId(changeRequestId)
                .parentId(parentId)
                .status("running").progressDone(0).progressTotal(total == null ? 0 : total)
                .inputTokens(0).outputTokens(0).startedTime(LocalDateTime.now()).durationMs(0L).build();
        runLogMapper.insert(log);
        return log.getId();
    }

    /** 开始一次运行 */
    public Long start(String type, String triggerType, Long repositoryId, Long changeRequestId, Integer total) {
        DevRunLogDO log = DevRunLogDO.builder().type(type).triggerType(triggerType)
                .operator(businessGuard.actorOrSystem()).repositoryId(repositoryId).changeRequestId(changeRequestId)
                .status("running").progressDone(0).progressTotal(total == null ? 0 : total)
                .inputTokens(0).outputTokens(0).startedTime(LocalDateTime.now()).durationMs(0L).build();
        runLogMapper.insert(log);
        return log.getId();
    }

    /** 定时任务的批次记录 */
    public Long startBatch(String type) {
        return start(type, "job", null, null, 0);
    }

    /** 记下触发关系：这条记录是由哪条记录触发的 */
    public void linkTrigger(Long id, Long triggerRunId) {
        if (id == null || triggerRunId == null) {
            return;
        }
        jdbcTemplate.update("UPDATE channel_dev_run_log SET trigger_run_id=? WHERE tenant_id=? AND id=?",
                triggerRunId, ChannelTenantContext.tenantId(), id);
    }

    /** 这一轮没有活干：把批次记录删掉（不写「空跑」记录，避免刷屏） */
    public void drop(Long id) {
        if (id == null) {
            return;
        }
        jdbcTemplate.update("DELETE FROM channel_dev_run_log WHERE tenant_id=? AND (id=? OR parent_id=?)",
                ChannelTenantContext.tenantId(), id, id);
    }

    public void progress(Long id, int done, Integer total) {
        if (id == null) {
            return;
        }
        jdbcTemplate.update("UPDATE channel_dev_run_log SET progress_done=?"
                + (total == null ? "" : ", progress_total=?") + " WHERE tenant_id=? AND id=?",
                total == null ? new Object[]{done, ChannelTenantContext.tenantId(), id}
                        : new Object[]{done, total, ChannelTenantContext.tenantId(), id});
    }

    public void finish(Long id, String status, String summary, Object detail, String error,
                       List<Long> aiRunIds, Integer inputTokens, Integer outputTokens, long startedMs) {
        if (id == null) {
            return;
        }
        // F-17：失败时用户可见的 summary 一律用 DevErrorHint 的中文原因（git 缺失、连不上库、超时…），
        // 原始异常只落 error 字段、进「技术详情」折叠；不再把 RuntimeException 原文塞进列表。
        String friendlySummary = summary;
        String hint = null;
        if ("failed".equals(status) && StrUtil.isNotBlank(error)) {
            DevErrorHint.Hint resolved = DevErrorHint.of(error);
            hint = resolved.hint();
            // 只有当 summary 还是占位的「xx失败」时才用中文原因替换，避免覆盖更具体的人话结论
            String reason = resolved.reason();
            if (StrUtil.isBlank(summary) || summary.endsWith("失败")) {
                friendlySummary = StrUtil.isBlank(reason) || "未知错误".equals(reason) ? summary : reason;
            }
        }
        jdbcTemplate.update("UPDATE channel_dev_run_log SET status=?, summary=?, detail_json=?, error=?, error_hint=?,"
                        + " ai_run_ids=?, input_tokens=?, output_tokens=?, ended_time=NOW(), duration_ms=?"
                        + " WHERE tenant_id=? AND id=?",
                status, StrUtil.maxLength(friendlySummary, 2000),
                detail == null ? null : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(detail),
                StrUtil.maxLength(error, 990), StrUtil.maxLength(hint, 500),
                aiRunIds == null ? null : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(aiRunIds),
                inputTokens == null ? 0 : inputTokens, outputTokens == null ? 0 : outputTokens,
                System.currentTimeMillis() - startedMs, ChannelTenantContext.tenantId(), id);
    }

    public void finish(Long id, String status, String summary, long startedMs) {
        finish(id, status, summary, null, null, null, null, null, startedMs);
    }

    /** 系统任务收尾：除了状态与结论，还要写 对象 / 内容 / 变化（研发日志五块） */
    public void finish(Long id, String status, String summary, Object detail, String error, List<Long> aiRunIds,
                       Integer inputTokens, Integer outputTokens, long startedMs,
                       List<Map<String, Object>> targets, List<Map<String, Object>> content,
                       List<Map<String, Object>> changes) {
        finish(id, status, summary, detail, error, aiRunIds, inputTokens, outputTokens, startedMs);
        jdbcTemplate.update("UPDATE channel_dev_run_log SET targets_json=?, content_json=?, changes_json=?"
                        + " WHERE tenant_id=? AND id=?",
                targets == null || targets.isEmpty() ? null
                        : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(targets),
                content == null || content.isEmpty() ? null
                        : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(content),
                changes == null || changes.isEmpty() ? null
                        : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(changes),
                ChannelTenantContext.tenantId(), id);
    }

    /** 对象 / 内容 / 变化 的小工具 */
    public static Map<String, Object> target(String type, Long id, String name) {
        return Map.of("type", type, "id", id == null ? 0 : id, "name", StrUtil.blankToDefault(name, ""));
    }

    public static Map<String, Object> kv(String label, Object value) {
        return Map.of("label", label, "value", value == null ? "" : String.valueOf(value));
    }

    public static Map<String, Object> change(String target, String field, Object before, Object after) {
        return Map.of("target", StrUtil.blankToDefault(target, ""), "field", field,
                "before", before == null ? "" : String.valueOf(before),
                "after", after == null ? "" : String.valueOf(after));
    }

    /** 人工操作日志入口：devLog.op("attach").target(...).content(...).success("...") */
    public DevLog op(String action) {
        return new DevLog(action);
    }

    /** 人工操作日志：谁、动作、对象、内容、变化、结果 */
    public class DevLog {
        private final String action;
        private final List<Map<String, Object>> targets = new java.util.ArrayList<>();
        private final List<Map<String, Object>> content = new java.util.ArrayList<>();
        private final List<Map<String, Object>> changes = new java.util.ArrayList<>();
        private Long repositoryId;
        private Long changeRequestId;
        private Long triggerRunId;
        private final long startedMs = System.currentTimeMillis();

        DevLog(String action) {
            this.action = action;
        }

        public DevLog target(String type, Long id, String name) {
            targets.add(Map.of("type", type, "id", id == null ? 0 : id, "name", StrUtil.blankToDefault(name, "")));
            if ("repository".equals(type) && id != null) {
                repositoryId = id;
            }
            if ("change_request".equals(type) && id != null) {
                changeRequestId = id;
            }
            return this;
        }

        public DevLog content(String label, Object value) {
            content.add(Map.of("label", label, "value", value == null ? "" : String.valueOf(value)));
            return this;
        }

        public DevLog change(String target, String field, Object before, Object after) {
            changes.add(Map.of("target", StrUtil.blankToDefault(target, ""), "field", field,
                    "before", before == null ? "" : String.valueOf(before),
                    "after", after == null ? "" : String.valueOf(after)));
            return this;
        }

        public DevLog trigger(Long runId) {
            this.triggerRunId = runId;
            return this;
        }

        public void success(String summary) {
            write("success", summary, null);
        }

        public void partial(String summary, String error) {
            write("partial", summary, error);
        }

        public void skipped(String summary) {
            write("skipped", summary, null);
        }

        public void fail(String error) {
            write("failed", DevErrorHint.of(error).reason(), error);
        }

        private void write(String status, String summary, String error) {
            // 没有登录用户（Job / 后台线程）就是系统任务，不能记成「人工操作」
            Long actor = businessGuard.actorOrSystem();
            boolean system = actor == null || actor == 0L;
            String category = system ? "task" : "operation";
            // 取值必须落在 ck_dev_run_log_trigger 允许的集合里（manual/job/auto）：
            // 原来系统任务写的是 "schedule"，不在集合内，导致后台任务写日志整条失败
            String trigger = system ? "job" : "manual";
            jdbcTemplate.update("INSERT INTO channel_dev_run_log(type, category, action, trigger_type, operator,"
                            + " repository_id, change_request_id, status, summary, targets_json, content_json,"
                            + " changes_json, error, error_hint, trigger_run_id, started_time, ended_time, duration_ms,"
                            + " tenant_id, creator, updater)"
                            + " VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW(), ?, ?, ?, ?)",
                    action, category, action, trigger, actor, repositoryId, changeRequestId, status,
                    StrUtil.maxLength(summary, 2000),
                    com.company.sales.framework.common.util.json.JsonUtils.toJsonString(targets),
                    content.isEmpty() ? null
                            : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(content),
                    changes.isEmpty() ? null
                            : com.company.sales.framework.common.util.json.JsonUtils.toJsonString(changes),
                    StrUtil.maxLength(error, 990),
                    error == null ? null : StrUtil.maxLength(DevErrorHint.of(error).hint(), 500),
                    triggerRunId, System.currentTimeMillis() - startedMs, ChannelTenantContext.tenantId(),
                    String.valueOf(actor), String.valueOf(actor));
        }
    }

    /** 运行记录分页 */
    public PageResult<DevRunLogDO> page(DevRunLogPageReqVO request) {
        businessGuard.requirePermission("channel:project-dev:query");
        LambdaQueryWrapperX<DevRunLogDO> wrapper = new LambdaQueryWrapperX<DevRunLogDO>()
                .eqIfPresent(DevRunLogDO::getType, request.getType())
                .eqIfPresent(DevRunLogDO::getStatus, request.getStatus())
                .eqIfPresent(DevRunLogDO::getTriggerType, request.getTriggerType())
                .eqIfPresent(DevRunLogDO::getCategory, request.getCategory())
                .eqIfPresent(DevRunLogDO::getAction, request.getAction())
                .inIfPresent(DevRunLogDO::getAction, request.getActionIn())
                .eqIfPresent(DevRunLogDO::getOperator, request.getOperator())
                .likeIfPresent(DevRunLogDO::getTargetsJson, request.getTargetKeyword())
                .eqIfPresent(DevRunLogDO::getRepositoryId, request.getRepositoryId())
                .geIfPresent(DevRunLogDO::getStartedTime, request.getStartTime())
                .leIfPresent(DevRunLogDO::getStartedTime, request.getEndTime())
                .orderByDesc(DevRunLogDO::getId);
        if (request.getOpportunityId() != null) {
            // 商机研发页签的「最近动作」：只看这个商机下仓库的记录
            wrapper.apply("repository_id IN (SELECT id FROM channel_dev_repository WHERE tenant_id = {0}"
                            + " AND opportunity_id = {1})",
                    ChannelTenantContext.tenantId(), request.getOpportunityId());
        }
        if (Boolean.TRUE.equals(request.getParentOnly())) {
            // 只看批次和单独的运行（没有父记录的）
            wrapper.and(w -> w.isNull(DevRunLogDO::getParentId).or().eq(DevRunLogDO::getParentId, 0));
        }
        if (Boolean.TRUE.equals(request.getExcludeRoutine())) {
            // 排除例行任务：成功且类型/动作属于同步类（拉取代码 / 同步仓库目录 / 同步提交）
            // 在数据库层过滤，分页 total 按过滤后的口径统计
            wrapper.not(w -> w.eq(DevRunLogDO::getStatus, "success")
                    .and(inner -> inner.in(DevRunLogDO::getType, ROUTINE_TYPES)
                            .or().in(DevRunLogDO::getAction, ROUTINE_TYPES)));
        }
        PageResult<DevRunLogDO> page = runLogMapper.selectPage(request, wrapper);
        fillNames(page.getList());
        return page;
    }

    /** 列表补仓库名、操作人昵称与子记录数（子记录显示仓库名，不显示编号） */
    private void fillNames(List<DevRunLogDO> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<Long> ids = new java.util.ArrayList<>();
        java.util.Set<Long> operatorIds = new java.util.LinkedHashSet<>();
        for (DevRunLogDO row : rows) {
            if (row.getRepositoryId() != null) {
                ids.add(row.getRepositoryId());
            }
            // F-34：操作人是 0/NULL 表示系统任务，不需要查昵称
            if (row.getOperator() != null && row.getOperator() > 0) {
                operatorIds.add(row.getOperator());
            }
        }
        Map<Long, String> names = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            String in = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT id, name FROM channel_dev_repository"
                    + " WHERE tenant_id=? AND id IN (" + in + ")", ChannelTenantContext.tenantId())) {
                names.put(((Number) item.get("id")).longValue(), item.get("name") == null ? null
                        : String.valueOf(item.get("name")));
            }
        }
        Map<Long, String> operatorNames = new java.util.HashMap<>();
        if (!operatorIds.isEmpty()) {
            String in = operatorIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            // 用户 id 全局唯一，只取昵称展示；单租户下运行日志 tenant_id=0 而用户 tenant_id=1，按租户过滤会全部落空
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT id, nickname FROM system_users"
                    + " WHERE deleted=b'0' AND id IN (" + in + ")")) {
                operatorNames.put(((Number) item.get("id")).longValue(), item.get("nickname") == null ? null
                        : String.valueOf(item.get("nickname")));
            }
        }
        // R3-09：子记录数一次 GROUP BY 取完，避免每行一次 COUNT
        Map<Long, Long> childCounts = new java.util.HashMap<>();
        String parentIn = rows.stream().map(DevRunLogDO::getId).filter(java.util.Objects::nonNull)
                .map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        if (!parentIn.isEmpty()) {
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT parent_id, COUNT(*) c FROM channel_dev_run_log"
                    + " WHERE tenant_id=? AND deleted=0 AND parent_id IN (" + parentIn + ") GROUP BY parent_id",
                    ChannelTenantContext.tenantId())) {
                childCounts.put(((Number) item.get("parent_id")).longValue(), ((Number) item.get("c")).longValue());
            }
        }
        for (DevRunLogDO row : rows) {
            row.setRepositoryName(row.getRepositoryId() == null ? null : names.get(row.getRepositoryId()));
            Long op = row.getOperator();
            row.setOperatorName(op == null || op <= 0 ? "系统" : operatorNames.getOrDefault(op, "用户 " + op));
            row.setChildCount(childCounts.getOrDefault(row.getId(), 0L));
        }
    }

    /** 详情：含子记录与这次运行里的 AI 调用。AI 输出可能带代码片段，只有那部分要求源码查看权限 */
    public Map<String, Object> detail(Long id) {
        businessGuard.requirePermission("channel:project-dev:query");
        DevRunLogDO log = runLogMapper.selectById(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("log", log);
        result.put("children", runLogMapper.selectList(new LambdaQueryWrapperX<DevRunLogDO>()
                .eq(DevRunLogDO::getParentId, id).orderByAsc(DevRunLogDO::getId)));
        // AI 输出可能带代码片段：有源码查看权限才返回
        if (log != null && StrUtil.isNotBlank(log.getAiRunIds()) && businessGuard.hasPermission("channel:dev-code:view")) {
            List<Map<String, Object>> aiRuns = new java.util.ArrayList<>();
            for (Map<String, Object> run : jdbcTemplate.queryForList("SELECT id, agent_code, model_id, status,"
                    + " input_tokens, output_tokens, duration_ms, error_summary, LEFT(output_content, 20000) AS output_content"
                    + " FROM channel_ai_run WHERE tenant_id=? AND id IN (" + idsOf(log.getAiRunIds()) + ")",
                    ChannelTenantContext.tenantId())) {
                Map<String, Object> item = new java.util.LinkedHashMap<>(run);
                // AI 输出可能带代码片段：显示与复制前先打码
                Object output = run.get("output_content");
                item.put("output_content", output == null ? null
                        : ChannelDevRepoAnalysisService.sanitize(String.valueOf(output)));
                aiRuns.add(item);
            }
            result.put("aiRuns", aiRuns);
        }
        return result;
    }

    private static String idsOf(String json) {
        String value = json.replaceAll("[^0-9,]", "");
        return StrUtil.isBlank(value) ? "0" : value;
    }

    /** 清理 90 天前的运行记录（挂在定时任务上） */
    public int cleanExpired() {
        // 人工操作保留 1 年，系统任务保留 90 天（方案 1.5）
        int a = jdbcTemplate.update("UPDATE channel_dev_run_log SET deleted=b'1' WHERE tenant_id=?"
                + " AND deleted=b'0' AND category='operation' AND started_time < DATE_SUB(NOW(), INTERVAL 1 YEAR)",
                ChannelTenantContext.tenantId());
        int b = jdbcTemplate.update("UPDATE channel_dev_run_log SET deleted=b'1' WHERE tenant_id=?"
                + " AND deleted=b'0' AND category<>'operation' AND started_time < DATE_SUB(NOW(), INTERVAL 90 DAY)",
                ChannelTenantContext.tenantId());
        return a + b;
    }

}
