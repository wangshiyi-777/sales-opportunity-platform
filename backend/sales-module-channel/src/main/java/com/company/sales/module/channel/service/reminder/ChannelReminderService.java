package com.company.sales.module.channel.service.reminder;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.reminderrule.ReminderRuleDO;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import com.company.sales.module.channel.dal.mysql.reminderrule.ReminderRuleMapper;
import com.company.sales.module.channel.dal.mysql.task.TaskMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.controller.admin.debtlimitation.vo.DebtLimitationRespVO;
import com.company.sales.module.channel.service.debtlimitation.ChannelDebtLimitationService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;


@Service
@Slf4j
public class ChannelReminderService {
    @Resource private ReminderRuleMapper ruleMapper;
    @Resource private TaskMapper taskMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Resource @org.springframework.context.annotation.Lazy private ChannelDebtLimitationService limitationService;
    @Resource private ChannelRiskSnoozeService snoozeService;
    @Resource private com.company.sales.module.channel.service.payable.ChannelPayableService payableService;

    private static final Set<String> PRIVATE_RISKS = Set.of("debt_promise_due", "debt_limitation",
            "deduction_pending_approval");
    private static final Set<String> CONTRACT_RISKS = Set.of("signed_not_invoiced", "accepted_not_invoiced",
            "overdue_receivable", "invoiced_not_received", "own_contract_unsigned", "annual_fee",
            "unplanned_receivable", "receivable_due_soon", "contract_promise_due");

    /** 系统自动关闭待办时写入的结果；只有这类待办在风险复现时会被重新激活 */
    static final String RESULT_AUTO_RESOLVED = "风险已解除或已生成新的提醒周期";
    static final String RESULT_FULLY_COLLECTED = "应收已全部核销";

    /**
     * 同一项目只提醒最早的未完成里程碑：不存在 sort_no（并列时 id）更小的未完成里程碑。
     * 这样「一个项目拖期冒出一串提醒」会收敛成最早那一条。
     */
    private static final String ONLY_EARLIEST_UNFINISHED_MILESTONE =
            " AND NOT EXISTS (SELECT 1 FROM channel_acceptance earlier"
                    + " WHERE earlier.project_id = acceptance.project_id AND earlier.tenant_id = acceptance.tenant_id"
                    + " AND earlier.deleted = 0 AND earlier.status IN ('not_started','in_progress')"
                    + " AND (earlier.sort_no < acceptance.sort_no"
                    + " OR (earlier.sort_no = acceptance.sort_no AND earlier.id < acceptance.id)))";

    public List<ChannelRiskRespVO> getRisks() {
        businessGuard.requirePermission("channel:task:query");
        return snoozeService.filter(stampFingerprint(collect(false, null)));
    }

    /** 供经营看板使用：不做权限校验，由调用方（看板接口）校验自身权限 */
    public List<ChannelRiskRespVO> risksForDashboard() {
        return snoozeService.filter(stampFingerprint(collect(false, null)));
    }

    /**
     * 当前可见的全部风险，**不排除已静默的**。
     *
     * <p>四期：静默接口要用它按「风险类型 + 商机/渠道」算服务端指纹。
     * 不能用 {@link #getRisks()}（会滤掉静默中的），否则同一条再静默一次就找不到指纹了。
     */
    public List<ChannelRiskRespVO> visibleRisksIncludingSnoozed() {
        return stampFingerprint(collect(false, null));
    }

    /** 只计算单个商机的风险（AI 跟进建议使用），避免为一个商机扫描全部数据 */
    public List<ChannelRiskRespVO> risksForOpportunity(Long opportunityId) {
        return stampFingerprint(collect(false, opportunityId));
    }

    /**
     * 「这条提醒是不是派给我的」：按收件人过滤，但不额外收窄可见性。
     *
     * <p>可见性要留给 {@link com.company.sales.module.channel.service.ChannelBusinessGuard#requireOpportunityWritableOrAssignee}
     * 那一步去判，这里只回答「提醒写给谁」。两步分开，报错才分得清是「不该我看这单」还是「这不是我的待办」。
     */
    public List<ChannelRiskRespVO> risksForOpportunity(Long opportunityId, boolean narrowToMe) {
        return stampFingerprint(collect(false, opportunityId, narrowToMe));
    }

    /** 指纹统一由后端生成，前端原样回传，避免两端拼法/时间格式不一致导致静默失效 */
    private static List<ChannelRiskRespVO> stampFingerprint(List<ChannelRiskRespVO> risks) {
        risks.forEach(risk -> risk.setFingerprint(ChannelRiskSnoozeService.fingerprint(risk)));
        return risks;
    }

    public int scan() {
        businessGuard.requirePermission("channel:task:scan");
        // 四期（B-32）：原来整轮扫描在一个事务里，并对每条风险 lockOpportunity，
        // 扫描期间所有业务写操作排队。现在改为「每条风险一个短事务」，
        // 见 {@link #doScan}：锁只在处理单条风险时持有。
        return doScan(businessGuard.actor().toString(), businessGuard.actor());
    }

    /**
     * 系统定时任务扫描：无登录用户，按租户执行，事件操作人记为系统(0)。
     * 由 {@code ChannelReminderJob} 经 {@code @TenantJob} 逐租户调用。
     */
    public int scanAsSystem() {
        return doScan("system", 0L);
    }

    /**
     * 扫描一轮：给每条「还在的风险」生成 / 更新待办，并关掉已解除的待办。
     *
     * <p>四期（B-32）：**不在一个大事务里跑**。原来整轮扫描持有所有相关商机的行锁，
     * 扫描期间全租户的写操作都得排队。现在每条风险一个独立短事务（{@link #inTx}），
     * 锁只在该条处理期间存在；单条失败只记日志，不影响其余风险。
     */
    private int doScan(String updaterLabel, Long actorUserId) {
        List<ChannelRiskRespVO> risks = collect(true, null);
        risks.sort(Comparator.comparing(ChannelRiskRespVO::getOpportunityId, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(ChannelRiskRespVO::getDedupKey));
        Set<String> keys = new HashSet<>();
        int created = 0;
        for (ChannelRiskRespVO risk : risks) {
            keys.add(risk.getDedupKey());
            try {
                created += inTx(() -> syncRisk(risk, updaterLabel, actorUserId));
            } catch (RuntimeException error) {
                log.warn("[scan][处理风险失败：dedupKey={}, {}]", risk.getDedupKey(), error.getMessage());
            }
        }
        syncClosedTasks(keys, updaterLabel, actorUserId);
        log.info("[scan][租户({}) 风险扫描完成，创建或重新激活 {} 条待办]", ChannelTenantContext.tenantId(), created);
        return created;
    }

    /** 在一个独立事务里执行（扫描按条提交，避免长时间持锁） */
    private int inTx(java.util.function.IntSupplier body) {
        var template = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        template.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Integer result = template.execute(status -> body.getAsInt());
        return result == null ? 0 : result;
    }

    /**
     * 同步一条风险到待办：新建 / 只更新负责人 / 风险复现重开。返回 1 表示有变化。
     */
    private int syncRisk(ChannelRiskRespVO risk, String updaterLabel, Long actorUserId) {
        if (risk.getOpportunityId() != null) {
            businessGuard.lockOpportunity(risk.getOpportunityId());
        }
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT id,status,result,owner_user_id FROM channel_task WHERE dedup_key=? AND tenant_id=? AND deleted=0 FOR UPDATE",
                risk.getDedupKey(), ChannelTenantContext.tenantId());
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            String status = String.valueOf(row.get("status"));
            if ("pending".equals(status) || "processing".equals(status)) {
                if (!java.util.Objects.equals(((Number) row.get("owner_user_id")).longValue(), risk.getOwnerUserId())) {
                    jdbcTemplate.update("UPDATE channel_task SET owner_user_id=?, title=?, updater=?, lock_version=lock_version+1"
                                    + " WHERE id=? AND tenant_id=?", risk.getOwnerUserId(), risk.getTitle(), updaterLabel,
                            row.get("id"), ChannelTenantContext.tenantId());
                }
                return 0;
            }
            // 用户已手动完成/取消的待办，在同一提醒周期内不再重新打开；进入下一周期会生成新的待办
            String result = row.get("result") == null ? null : String.valueOf(row.get("result"));
            if (!RESULT_AUTO_RESOLVED.equals(result) && !RESULT_FULLY_COLLECTED.equals(result)) {
                return 0;
            }
            Long taskId = ((Number) row.get("id")).longValue();
            jdbcTemplate.update("UPDATE channel_task SET status='pending', owner_user_id=?, title=?, content=?, due_time=?,"
                            + " completed_by=NULL, completed_time=NULL, result=NULL, lock_version=lock_version+1, updater=?"
                            + " WHERE id=? AND tenant_id=? AND status NOT IN ('pending','processing')",
                    risk.getOwnerUserId(), risk.getTitle(), "请核对当前进展并记录下一步处理结果", risk.getDueTime(),
                    updaterLabel, taskId, ChannelTenantContext.tenantId());
            if (risk.getOpportunityId() != null) {
                businessGuard.record(risk.getOpportunityId(), "task", taskId, "reopen", null,
                        Map.of("kind", risk.getKind(), "targetId", risk.getTargetId()), "风险复现，重新激活内部风险提醒", actorUserId);
            }
            return 1;
        }
        TaskDO task = new TaskDO();
        task.setOpportunityId(risk.getOpportunityId());
        task.setChannelPartyId(risk.getChannelPartyId());
        task.setOwnerUserId(risk.getOwnerUserId());
        task.setRuleId(risk.getRuleId());
        task.setDedupKey(risk.getDedupKey());
        task.setKind(risk.getKind());
        task.setTargetType(risk.getTargetType());
        task.setTargetId(risk.getTargetId());
        task.setTitle(risk.getTitle());
        task.setContent("请核对当前进展并记录下一步处理结果");
        task.setDueTime(risk.getDueTime());
        task.setStatus("pending");
        task.setLockVersion(0);
        try {
            taskMapper.insert(task);
        } catch (DuplicateKeyException error) {
            log.info("[scan][dedup_key({}) 已被并发扫描创建，跳过]", risk.getDedupKey());
            return 0;
        }
        if (task.getOpportunityId() != null) {
            businessGuard.record(task.getOpportunityId(), "task", task.getId(), "create", null,
                    Map.of("kind", risk.getKind(), "targetId", risk.getTargetId()), "生成内部风险提醒", actorUserId);
        }
        return 1;
    }

    /** 关掉本轮不再出现的待办（风险已解除 / 已进入新周期），同样按条提交 */
    private void syncClosedTasks(Set<String> keys, String updaterLabel, Long actorUserId) {
        List<Map<String, Object>> open = jdbcTemplate.queryForList("SELECT task.id,task.opportunity_id,task.dedup_key FROM channel_task task"
                + " JOIN channel_opportunity op ON op.id=task.opportunity_id AND op.tenant_id=task.tenant_id"
                + " WHERE task.rule_id IS NOT NULL AND task.tenant_id=? AND task.deleted=0 AND op.deleted=0"
                + " AND task.status IN ('pending','processing') AND " + businessGuard.visibility("op", true)
                + " ORDER BY task.opportunity_id",
                ChannelTenantContext.tenantId());
        for (Map<String, Object> row : open) {
            if (keys.contains(row.get("dedup_key").toString())) {
                continue;
            }
            Long opportunityId = ((Number) row.get("opportunity_id")).longValue();
            Long taskId = ((Number) row.get("id")).longValue();
            try {
                inTx(() -> {
                    businessGuard.lockOpportunity(opportunityId);
                    jdbcTemplate.update("UPDATE channel_task SET status='cancelled',result=?,lock_version=lock_version+1,updater=?"
                                    + " WHERE id=? AND tenant_id=? AND status IN ('pending','processing')", RESULT_AUTO_RESOLVED,
                            updaterLabel, taskId, ChannelTenantContext.tenantId());
                    businessGuard.record(opportunityId, "task", taskId, "cancel", null, null,
                            "自动关闭已解除或旧周期风险提醒", actorUserId);
                    return 1;
                });
            } catch (RuntimeException error) {
                log.warn("[scan][关闭待办失败：taskId={}, {}]", taskId, error.getMessage());
            }
        }
        // 渠道级待办（无商机）：风险解除或进入新周期时同样自动关闭
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id,dedup_key FROM channel_task WHERE rule_id IS NOT NULL"
                + " AND opportunity_id IS NULL AND tenant_id=? AND deleted=0 AND status IN ('pending','processing')",
                ChannelTenantContext.tenantId())) {
            // 历史数据里 dedup_key 可能为空（早期版本 / 导入）：空指针会让整轮「自动关闭」停掉，
            // 空键说明这条待办已失去判定依据，按「风险已解除」关掉即可。
            Object dedupKey = row.get("dedup_key");
            if (dedupKey == null || !keys.contains(dedupKey.toString())) {
                jdbcTemplate.update("UPDATE channel_task SET status='cancelled',result=?,lock_version=lock_version+1,updater=?"
                        + " WHERE id=? AND tenant_id=? AND status IN ('pending','processing')", RESULT_AUTO_RESOLVED,
                        updaterLabel, ((Number) row.get("id")).longValue(), ChannelTenantContext.tenantId());
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeTaskStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:task:update");
        TaskDO observed = taskMapper.selectById(request.getId());
        if (observed == null || !canReadRiskKind(observed.getKind())) {
            throw exception(TASK_NOT_EXISTS);
        }
        if (observed.getOpportunityId() != null) {
            if (java.util.Objects.equals(observed.getOwnerUserId(), businessGuard.actor())) {
                businessGuard.lock("channel_opportunity", observed.getOpportunityId());
            } else {
                businessGuard.lockOpportunity(observed.getOpportunityId());
            }
        } else if (!java.util.Objects.equals(observed.getOwnerUserId(), businessGuard.actor())) {
            // 渠道级待办（还款承诺、诉讼时效）没有商机可校验，只允许负责人处理
            throw exception(TASK_NOT_EXISTS);
        }
        TaskDO current = taskMapper.selectForUpdate(request.getId());
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        boolean allowed = "pending".equals(current.getStatus()) && Set.of("processing","completed","cancelled").contains(request.getStatus())
                || "processing".equals(current.getStatus()) && Set.of("completed","cancelled").contains(request.getStatus());
        if (!allowed) {
            throw exception(INVALID_STATE);
        }
        if (Set.of("completed","cancelled").contains(request.getStatus()) && (request.getReason() == null || request.getReason().isBlank())) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        TaskDO update = new TaskDO();
        update.setStatus(request.getStatus());
        update.setResult(request.getReason());
        update.setLockVersion(expected + 1);
        if ("completed".equals(request.getStatus())) {
            update.setCompletedBy(businessGuard.actor());
            update.setCompletedTime(LocalDateTime.now());
        }
        if (taskMapper.update(update, new LambdaUpdateWrapper<TaskDO>().eq(TaskDO::getId, current.getId()).eq(TaskDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if (current.getOpportunityId() != null) {
            businessGuard.record(current.getOpportunityId(), "task", current.getId(), "change_status",
                    Map.of("status", current.getStatus()), Map.of("status", request.getStatus()), "记录内部待办处理结果");
        }
    }

    public boolean canReadRiskKind(String kind) {
        return canReadRiskKind(kind, null);
    }

    /**
     * 指定用户能否读某类风险（能力取并集，多角不互斥）。
     *
     * <p>{@code userId == null} 表示沿用当前登录态（HTTP 请求路径）；后台定时任务（每日简报推送）
     * 没有登录态，必须显式传 userId 才判得准，绝不读请求级 {@code getLoginUserId()}。
     */
    public boolean canReadRiskKind(String kind, Long userId) {
        if (kind == null) {
            return true;
        }
        if (PRIVATE_RISKS.contains(kind)) {
            return hasPermission(userId, "channel:finance:secret");
        }
        if ("payable_due".equals(kind)) {
            return hasPermission(userId, "channel:finance:cost-accounting");
        }
        if (Set.of("stale_opportunity", "planned_follow_up", "solution_feedback", "quote_feedback").contains(kind)) {
            return hasPermission(userId, "channel:finance:presales");
        }
        return !CONTRACT_RISKS.contains(kind) || hasPermission(userId, "channel:finance:contract");
    }

    /** userId 为空走登录态；非空时按人判定（后台任务用）。 */
    private boolean hasPermission(Long userId, String permission) {
        return userId == null ? businessGuard.hasPermission(permission) : businessGuard.hasPermission(userId, permission);
    }

    private List<ChannelRiskRespVO> collect(boolean write, Long opportunityId) {
        return collect(write, opportunityId, true);
    }

    private List<ChannelRiskRespVO> collect(boolean write, Long opportunityId, boolean narrowToMe) {
        LocalDateTime now = LocalDateTime.now();
        List<ChannelRiskRespVO> risks = new ArrayList<>();
        Long boss = businessGuard.preferredRoleUser("channel_boss");
        Long finance = businessGuard.preferredRoleUser("channel_finance");
        String assignedFinance = finance != null ? String.valueOf(finance) : boss != null ? String.valueOf(boss) : "NULL";
        for (ReminderRuleDO rule : ruleMapper.selectEffective(ChannelTenantContext.tenantId())) {
            if (!Boolean.TRUE.equals(rule.getEnabled())) {
                continue;
            }
            if (!write && !canReadRiskKind(rule.getKind())) {
                continue;
            }
            String table;
            String resource;
            String select;
            String joins;
            String condition;
            String due;
            long days = rule.getThresholdDays();
            switch (rule.getKind()) {
                case "debt_promise_due" -> {
                    // 28 渠道级：电信承诺的还款日临近（阈值=提前天数）
                    if (opportunityId == null) {
                        List<ChannelRiskRespVO> privateRisks = promiseRisks(rule, now);
                        if (boss != null) {
                            privateRisks.forEach(risk -> risk.setOwnerUserId(boss));
                        }
                        risks.addAll(privateRisks);
                    }
                    continue;
                }
                case "debt_limitation" -> {
                    // 53 渠道级：诉讼时效临近，起算日与「诉讼时效」页同一算法（阈值=提前天数）
                    if (opportunityId == null) {
                        List<ChannelRiskRespVO> privateRisks = limitationRisks(rule, now);
                        if (boss != null) {
                            privateRisks.forEach(risk -> risk.setOwnerUserId(boss));
                        }
                        risks.addAll(privateRisks);
                    }
                    continue;
                }
                case "payable_due" -> {
                    // 35 背靠背应付：项目回款已够付这笔应付，提醒安排付款（有约定付款日的提前阈值天数）
                    resource = "payable"; table = "payable";
                    select = "payable.id,COALESCE(" + assignedFinance + ",op.owner_user_id),payable.payee";
                    joins = " JOIN channel_payable payable ON payable.opportunity_id=op.id AND payable.tenant_id=op.tenant_id";
                    Set<Long> ready = payableService.payableIdsForReminders();
                    if (ready.isEmpty()) {
                        continue;
                    }
                    condition = "payable.deleted=0 AND payable.status='open' AND payable.id IN ("
                            + ready.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")) + ")";
                    due = "COALESCE(DATE_SUB(payable.due_date,INTERVAL " + days + " DAY),DATE(payable.create_time))";
                }
                case "stale_opportunity" -> {
                    table = "op"; resource = "opportunity";
                    select = "op.id,op.owner_user_id,op.name";
                    joins = "";
                    condition = "op.stage IN ('new','discovery','proposal','quotation','negotiation')";
                    due = "DATE_ADD(COALESCE(op.last_follow_up_time,op.create_time), INTERVAL " + days + " DAY)";
                }
                case "solution_feedback", "quote_feedback" -> {
                    boolean solution = "solution_feedback".equals(rule.getKind());
                    resource = solution ? "solution_version" : "quote_version";
                    table = "version";
                    select = "version.id,op.owner_user_id,op.name";
                    joins = " JOIN channel_" + resource + " version ON version.opportunity_id=op.id AND version.tenant_id=op.tenant_id";
                    condition = "version.deleted=0 AND version.status='sent'";
                    due = "COALESCE(version.feedback_due_time,DATE_ADD(version.sent_time,INTERVAL " + days + " DAY))";
                }
                case "own_contract_unsigned" -> {
                    resource = "contract"; table = "contract";
                    select = "contract.id,COALESCE(contract.owner_user_id,op.owner_user_id),contract.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.kind='upstream' AND contract.status='signed'"
                            + " AND (NOT EXISTS(SELECT 1 FROM channel_contract_relation relation WHERE relation.upstream_contract_id=contract.id"
                            + " AND relation.tenant_id=op.tenant_id AND relation.deleted=0)"
                            + " OR EXISTS(SELECT 1 FROM channel_contract_relation relation JOIN channel_contract own_contract"
                            + " ON own_contract.id=relation.own_contract_id AND own_contract.tenant_id=relation.tenant_id"
                            + " WHERE relation.upstream_contract_id=contract.id AND relation.tenant_id=op.tenant_id"
                            + " AND relation.deleted=0 AND own_contract.deleted=0 AND own_contract.status NOT IN ('signed','terminated')))";
                    due = "DATE_ADD(contract.signed_date,INTERVAL " + days + " DAY)";
                }
                case "overdue_receivable", "receivable_due_soon" -> {
                    resource = "receivable_plan"; table = "p";
                    select = "p.id,COALESCE(p.owner_user_id,op.owner_user_id),p.name,c.id contract_id, (p.amount - " + PLAN_SETTLED + ") risk_amount";
                    joins = " JOIN channel_contract c ON c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                            + " JOIN channel_receivable_plan p ON p.contract_id=c.id AND p.tenant_id=op.tenant_id";
                    condition = "c.deleted=0 AND c.kind='own' AND " + SIGNED
                            + " AND p.deleted=0 AND p.status='active' AND p.amount>" + PLAN_SETTLED;
                    if ("receivable_due_soon".equals(rule.getKind())) {
                        condition += " AND p.due_date>=CURRENT_DATE";
                        due = "DATE_SUB(p.due_date,INTERVAL " + days + " DAY)";
                    } else {
                        due = "DATE_ADD(p.due_date,INTERVAL " + (days + 1) + " DAY)";
                    }
                }
                case "unconfirmed_change" -> {
                    resource = "change"; table = "change_record";
                    select = "change_record.id,CASE WHEN change_record.status='pending_confirmation' THEN op.owner_user_id"
                            + " ELSE COALESCE(project.owner_user_id,op.owner_user_id) END,change_record.title";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id"
                            + " JOIN channel_change change_record ON change_record.project_id=project.id AND change_record.tenant_id=op.tenant_id";
                    condition = "project.deleted=0 AND change_record.deleted=0 AND change_record.status IN ('draft','assessing','pending_confirmation')";
                    due = "DATE_ADD(change_record.requested_time,INTERVAL " + days + " DAY)";
                }
                case "signed_not_invoiced", "unplanned_receivable" -> {
                    boolean unplanned = "unplanned_receivable".equals(rule.getKind());
                    resource = unplanned ? "contract" : "invoice"; table = "c";
                    select = "c.id,COALESCE(" + assignedFinance + ",c.owner_user_id,op.owner_user_id),"
                            + (unplanned ? "CONCAT(c.name, COALESCE(CONCAT(' · ',(SELECT pr.payment_handover_note"
                            + " FROM channel_project pr WHERE pr.own_contract_id=c.id AND pr.tenant_id=c.tenant_id AND pr.deleted=0"
                            + " ORDER BY pr.id DESC LIMIT 1)),''))" : "c.name");
                    joins = " JOIN channel_contract c ON c.opportunity_id=op.id AND c.tenant_id=op.tenant_id";
                    condition = "c.deleted=0 AND c.kind='own' AND " + SIGNED + " AND c.signed_date IS NOT NULL";
                    if (unplanned) {
                        condition += " AND " + EFFECTIVE_AMOUNT + ">COALESCE((SELECT SUM(p.amount) FROM channel_receivable_plan p"
                                + " WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0 AND p.status='active'),0)";
                        due = "c.signed_date";
                    } else {
                        condition += " AND " + CONTRACT_INVOICED + "=0";
                        due = "DATE_ADD(c.signed_date,INTERVAL " + days + " DAY)";
                    }
                }
                case "invoiced_not_received" -> {
                    resource = "invoice"; table = "invoice";
                    select = "invoice.id,COALESCE(op.owner_user_id,invoice.owner_user_id),invoice.code,c.id contract_id,"
                            // 标题里给「这张发票还差多少」：发票金额扣掉已红冲的部分
                            + " (invoice.amount - COALESCE((SELECT SUM(red.amount) FROM channel_invoice red"
                            + "   WHERE red.red_of_invoice_id=invoice.id AND red.tenant_id=op.tenant_id AND red.deleted=0"
                            + "   AND red.status='red_offset'),0)) risk_amount";
                    joins = " JOIN channel_invoice invoice ON invoice.opportunity_id=op.id AND invoice.tenant_id=op.tenant_id"
                            + " JOIN channel_contract c ON c.id=invoice.contract_id AND c.tenant_id=invoice.tenant_id";
                    condition = "c.deleted=0 AND c.kind='own' AND " + SIGNED + " AND invoice.deleted=0 AND invoice.status='issued'"
                            + " AND invoice.amount>COALESCE((SELECT SUM(red.amount) FROM channel_invoice red"
                            + " WHERE red.red_of_invoice_id=invoice.id AND red.tenant_id=op.tenant_id AND red.deleted=0 AND red.status='red_offset'),0)"
                            + " AND EXISTS (SELECT 1 FROM channel_invoice_allocation a JOIN channel_receivable_plan p"
                            + " ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id AND p.deleted=0 AND p.status='active'"
                            + " WHERE a.invoice_id=invoice.id AND a.tenant_id=invoice.tenant_id AND a.deleted=0 AND a.status='active'"
                            + " AND " + PLAN_INVOICED + ">" + PLAN_SETTLED + ")";
                    // R2-10：导入发票可能没有开票日（原表未记录），用创建日兜底起算，避免这张永远的到账催款漏掉
                    due = "DATE_ADD(COALESCE(invoice.issued_date, DATE(invoice.create_time)),INTERVAL " + days + " DAY)";
                }
                case "accepted_not_invoiced" -> {
                    resource = "receivable_plan"; table = "p";
                    select = "p.id,COALESCE(" + assignedFinance + ",p.owner_user_id,op.owner_user_id),p.name,"
                            // 催开票也要说清「还差多少票没开」：本期应收减去本期已开票
                            + " (p.amount - " + PLAN_INVOICED + ") risk_amount";
                    joins = " JOIN channel_contract c ON c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0"
                            + " JOIN channel_receivable_plan p ON p.contract_id=c.id AND p.tenant_id=op.tenant_id"
                            + " JOIN channel_acceptance acceptance ON acceptance.id=p.acceptance_id AND acceptance.tenant_id=op.tenant_id AND acceptance.deleted=0";
                    condition = "acceptance.status='passed' AND p.deleted=0 AND p.status='active' AND p.trigger_type='milestone'"
                            + " AND p.amount>" + PLAN_INVOICED;
                    due = "DATE_ADD(COALESCE(DATE(acceptance.completed_time),DATE(acceptance.update_time)),INTERVAL " + days + " DAY)";
                }
                case "planned_follow_up" -> {
                    resource = "opportunity"; table = "op";
                    select = "op.id,op.owner_user_id,CONCAT(op.name,' · ',COALESCE(op.next_action,'请跟进当前进展'))";
                    joins = "";
                    condition = "op.stage IN ('new','discovery','proposal','quotation','negotiation') AND op.next_follow_up_time IS NOT NULL";
                    due = "DATE(op.next_follow_up_time)";
                }
                case "contract_promise_due" -> {
                    resource = "receivable_collection"; table = "rc";
                    select = "rc.id,COALESCE(NULLIF(CAST(rc.creator AS UNSIGNED),0),op.owner_user_id),op.name";
                    joins = " JOIN channel_receivable_collection rc ON rc.opportunity_id=op.id AND rc.tenant_id=op.tenant_id";
                    condition = "rc.deleted=0 AND rc.promise_status='open'";
                    due = "rc.promised_pay_date";
                }
                case "deduction_pending_approval" -> {
                    if (boss == null) {
                        continue;
                    }
                    resource = "receivable_deduction"; table = "ded";
                    select = "ded.id," + boss + ",op.name";
                    joins = " JOIN channel_receivable_deduction ded ON ded.opportunity_id=op.id AND ded.tenant_id=op.tenant_id";
                    condition = "ded.deleted=0 AND ded.status='pending_approval'";
                    due = "DATE(ded.create_time)";
                }
                case "dev_stale" -> {
                    // 交付中的定开项目超过阈值天数没有提交（还没挂仓库、或一次提交都没有，也算停滞）
                    resource = "project"; table = "project";
                    select = "project.id,COALESCE(project.owner_user_id,op.owner_user_id),project.name";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id";
                    condition = "project.deleted=0 AND project.need_dev=b'1' AND project.status='delivering'";
                    // 最近活跃 = 最近一次提交 或 最近一次合并请求更新（功能分支还没合并也不算停滞）
                    due = "DATE_ADD(COALESCE(NULLIF(GREATEST("
                            + "COALESCE((SELECT MAX(commit.committed_at) FROM channel_dev_commit commit"
                            + " JOIN channel_dev_repository repo ON repo.id=commit.repository_id AND repo.tenant_id=commit.tenant_id"
                            + " WHERE repo.project_id=project.id AND repo.tenant_id=op.tenant_id AND repo.deleted=0"
                            + " AND commit.tenant_id=op.tenant_id AND commit.deleted=0), '1970-01-01'),"
                            + "COALESCE((SELECT MAX(cr.updated_at) FROM channel_dev_change_request cr"
                            + " JOIN channel_dev_repository repo2 ON repo2.id=cr.repository_id AND repo2.tenant_id=cr.tenant_id"
                            + " WHERE repo2.project_id=project.id AND repo2.tenant_id=op.tenant_id AND repo2.deleted=0"
                            + " AND cr.tenant_id=op.tenant_id AND cr.deleted=0), '1970-01-01')), '1970-01-01'),"
                            + " project.actual_start_date, DATE(project.update_time)), INTERVAL " + days + " DAY)";
                }
                case "review_blocker" -> {
                    // 未关闭的 blocker 问题打开超过阈值天数（默认 3 天）
                    // 内部项目没有商机，单独按项目负责人提醒
                    if (opportunityId == null) {
                        risks.addAll(internalBlockerRisks(rule, now));
                    }
                    resource = "issue"; table = "issue";
                    select = "issue.id,COALESCE(project.owner_user_id,op.owner_user_id),issue.title";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id"
                            + " AND project.deleted=0"
                            + " JOIN channel_dev_repository repo ON repo.project_id=project.id AND repo.tenant_id=op.tenant_id"
                            + " AND repo.deleted=0"
                            + " JOIN channel_ai_review_issue issue ON issue.repository_id=repo.id AND issue.tenant_id=op.tenant_id"
                            + " AND issue.deleted=0";
                    condition = "issue.severity='blocker' AND issue.status IN ('open','adopted')";
                    due = "DATE_ADD(issue.create_time, INTERVAL " + days + " DAY)";
                }
                case "annual_fee" -> {
                    // 18 按年合同临近到期（阈值=提前天数），提醒续签与开票
                    resource = "contract"; table = "contract";
                    select = "contract.id,COALESCE(contract.owner_user_id,op.owner_user_id),contract.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.annual=b'1' AND contract.status IN ('signed','terminated')"
                            + " AND contract.end_date IS NOT NULL AND contract.end_date>=CURRENT_DATE";
                    due = "DATE_SUB(contract.end_date,INTERVAL " + days + " DAY)";
                }
                case "milestone_due" -> {
                    // 里程碑快到期：计划日期前 N 天仍未完成（阈值=提前天数）
                    resource = "acceptance"; table = "acceptance";
                    select = "acceptance.id,COALESCE(project.owner_user_id,op.owner_user_id),"
                            + "CONCAT(project.name,' · ',acceptance.name,' 还有 ',DATEDIFF(acceptance.planned_date,CURRENT_DATE),' 天到期')";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id AND project.deleted=0"
                            + " JOIN channel_acceptance acceptance ON acceptance.project_id=project.id AND acceptance.tenant_id=op.tenant_id AND acceptance.deleted=0";
                    condition = "acceptance.status IN ('not_started','in_progress') AND acceptance.planned_date IS NOT NULL"
                            + " AND acceptance.planned_date >= CURRENT_DATE" + ONLY_EARLIEST_UNFINISHED_MILESTONE;
                    due = "DATE_SUB(acceptance.planned_date, INTERVAL " + days + " DAY)";
                }
                case "milestone_overdue" -> {
                    // 里程碑超期：过了计划日期仍未完成，当天起每 repeat_interval_days 天再提
                    resource = "acceptance"; table = "acceptance";
                    select = "acceptance.id,COALESCE(project.owner_user_id,op.owner_user_id),"
                            + "CONCAT(project.name,' · ',acceptance.name,' 超期 ',DATEDIFF(CURRENT_DATE,acceptance.planned_date),' 天')";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id AND project.deleted=0"
                            + " JOIN channel_acceptance acceptance ON acceptance.project_id=project.id AND acceptance.tenant_id=op.tenant_id AND acceptance.deleted=0";
                    condition = "acceptance.status IN ('not_started','in_progress') AND acceptance.planned_date IS NOT NULL AND acceptance.planned_date < CURRENT_DATE"
                            + ONLY_EARLIEST_UNFINISHED_MILESTONE;
                    due = "acceptance.planned_date";
                }
                default -> throw exception(INVALID_CONFIGURATION);
            }
            String sql = "SELECT " + select + ",op.id opportunity_id," + due + " risk_due FROM channel_opportunity op" + joins
                    + " WHERE op.tenant_id=? AND op.deleted=0 AND " + condition + " AND " + due + "<=? AND " + businessGuard.visibility("op", write)
                    + (opportunityId == null ? "" : " AND op.id=" + opportunityId.longValue())
                    + " ORDER BY op.id," + table + ".id";
            risks.addAll(jdbcTemplate.query(sql, (row, rowIndex) -> {
                ChannelRiskRespVO risk = new ChannelRiskRespVO();
                risk.setTargetId(row.getLong(1));
                risk.setOwnerUserId(row.getLong(2));
                String title = rule.getName() + "：" + row.getString(3);
                // 收款类待办把金额写进标题：「逾期回款：首款 13.5 万」一眼看出哪笔最急最贵
                java.math.BigDecimal riskAmount = null;
                try {
                    riskAmount = row.getBigDecimal("risk_amount");
                } catch (java.sql.SQLException ignored) {
                    // 非收款类风险没有这一列
                }
                // 金额只放进 amount 字段，不再拼进标题：标题保持业务语义，
                // 由前端按统一格式（万元缩写、千分位）渲染，避免两端文案口径不一致。
                if (riskAmount != null && riskAmount.signum() > 0) {
                    risk.setAmount(riskAmount);
                }
                risk.setTitle(title.substring(0, Math.min(200, title.length())));
                risk.setOpportunityId(row.getLong("opportunity_id"));
                try {
                    long contractId = row.getLong("contract_id");
                    if (!row.wasNull()) {
                        risk.setContractId(contractId);
                    }
                } catch (java.sql.SQLException ignored) {
                    // 其他类型风险没有 contract_id 列，忽略
                }
                risk.setDueTime(row.getTimestamp("risk_due").toLocalDateTime());
                risk.setRuleId(rule.getId());
                risk.setKind(rule.getKind());
                risk.setTargetType(resource);
                long bucket = Math.max(0, Duration.between(risk.getDueTime(), now).toDays()) / rule.getRepeatIntervalDays();
                risk.setDedupKey(rule.getId() + "|" + resource + "|" + risk.getTargetId() + "|" + risk.getDueTime() + "|" + bucket);
                return risk;
            }, ChannelTenantContext.tenantId(), now));
        }
        if (!write && narrowToMe && !businessGuard.hasPermission("channel:finance:secret")) {
            Long actor = businessGuard.actor();
            risks.removeIf(risk -> !java.util.Objects.equals(risk.getOwnerUserId(), actor));
        }
        // 待办箱按紧急程度：到期越早越靠前（已逾期的在最前）
        risks.sort(Comparator.comparing(ChannelRiskRespVO::getDueTime, Comparator.nullsLast(Comparator.naturalOrder())));
        stampLastTouch(risks);
        return risks;
    }

    /**
     * 「这单上次有人动是几天前、上次怎么联系的」：天数取最近一次跟进、最近一条业务事件、以及建单时间的最大者。
     * 逾期金额再大，只要上周刚催过一遍，催款单上就不该还像没人管；
     * 反过来金额不大但三个月没人碰，才是最怕烂在手里的。联系方式只给「电话/微信」这类方式，不带正文（敏感）。
     */
    private void stampLastTouch(List<ChannelRiskRespVO> risks) {
        List<Long> ids = risks.stream().map(ChannelRiskRespVO::getOpportunityId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        Map<Long, java.time.LocalDate> latest = new java.util.HashMap<>();
        String placeholders = ids.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(","));
        List<Object> args = new ArrayList<>(ids);
        args.add(ChannelTenantContext.tenantId());
        // 「上次怎么联系的」按商机批量取一条：跟进表没有「结果」列，只取方式，不猜内容。
        // 不用 JOIN 派生表（原生 SQL 里 JOIN 容易与租户/软删条件打架），直接按最近一次跟进时间取。
        Map<Long, String> lastSummary = new java.util.HashMap<>();
        jdbcTemplate.query("SELECT f.opportunity_id AS opp_id, f.method AS follow_method FROM channel_follow_up f"
                + " WHERE f.tenant_id=? AND f.deleted=0 AND f.occurred_time=("
                + "   SELECT MAX(g.occurred_time) FROM channel_follow_up g"
                + "   WHERE g.opportunity_id=f.opportunity_id AND g.tenant_id=f.tenant_id AND g.deleted=0)",
                rs -> {
                    String method = rs.getString("follow_method");
                    if (method != null && !method.isBlank()) {
                        // 方式是「怎么联系」，别说成「上次电话」：那条跟进可能已经是半年前，读起来像刚打过
                        lastSummary.put(rs.getLong("opp_id"), "上次是" + methodLabel(method) + "联系");
                    }
                }, ChannelTenantContext.tenantId());
        jdbcTemplate.query("SELECT op.id, op.create_time,"
                + " (SELECT MAX(f.occurred_time) FROM channel_follow_up f WHERE f.opportunity_id=op.id AND f.tenant_id=op.tenant_id AND f.deleted=0) follow_time,"
                + " (SELECT MAX(e.occurred_time) FROM channel_event e WHERE e.opportunity_id=op.id AND e.tenant_id=op.tenant_id AND e.deleted=0) event_time"
                + " FROM channel_opportunity op WHERE op.id IN (" + placeholders + ") AND op.tenant_id=? AND op.deleted=0",
                rs -> {
                    java.sql.Timestamp create = rs.getTimestamp("create_time");
                    java.sql.Timestamp follow = rs.getTimestamp("follow_time");
                    java.sql.Timestamp event = rs.getTimestamp("event_time");
                    java.time.LocalDate date = create == null ? null : create.toLocalDateTime().toLocalDate();
                    for (java.sql.Timestamp ts : new java.sql.Timestamp[]{follow, event}) {
                        if (ts != null && (date == null || ts.toLocalDateTime().toLocalDate().isAfter(date))) {
                            date = ts.toLocalDateTime().toLocalDate();
                        }
                    }
                    latest.put(rs.getLong("id"), date);
                }, args.toArray());
        for (ChannelRiskRespVO risk : risks) {
            java.time.LocalDate date = latest.get(risk.getOpportunityId());
            if (date != null) {
                risk.setDaysSinceProgress((int) ChronoUnit.DAYS.between(date, today));
            }
            String summary = lastSummary.get(risk.getOpportunityId());
            if (summary != null) {
                risk.setLastTouchSummary(summary);
            }
        }
    }

    /** 跟进方式转人话 */
    private static String methodLabel(String method) {
        String raw = method == null || method.isBlank() ? "other" : method;
        return switch (raw) {
            case "phone" -> "电话";
            case "chat", "wechat" -> "微信";
            case "meeting" -> "面谈";
            case "email" -> "邮件";
            default -> "其他";
        };
    }


    private List<ChannelRiskRespVO> promiseRisks(ReminderRuleDO rule, LocalDateTime now) {
        long days = rule.getThresholdDays();
        String due = "DATE_SUB(pr.promised_date,INTERVAL " + days + " DAY)";
        return jdbcTemplate.query("SELECT pr.id, party.owner_user_id, party.name, pr.amount, pr.promised_date, pr.channel_party_id,"
                        + " " + due + " AS risk_due FROM channel_debt_promise pr"
                        + " JOIN channel_party party ON party.id=pr.channel_party_id AND party.tenant_id=pr.tenant_id AND party.deleted=0"
                        + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial') AND " + due + "<=?"
                        + " ORDER BY pr.promised_date, pr.id",
                (row, index) -> {
                    java.math.BigDecimal amount = row.getBigDecimal("amount");
                    String title = rule.getName() + "：" + row.getString("name") + " 承诺 " + row.getDate("promised_date")
                            + (amount == null ? "" : " 还 " + amount.stripTrailingZeros().toPlainString() + " 元");
                    return channelRisk(rule, now, "debt_promise", row.getLong("id"), row.getLong("channel_party_id"),
                            row.getLong("owner_user_id"), title, row.getTimestamp("risk_due").toLocalDateTime());
                }, ChannelTenantContext.tenantId(), now);
    }

    /** 内部项目（没有商机）的 blocker 问题：发给项目负责人 */
    private List<ChannelRiskRespVO> internalBlockerRisks(ReminderRuleDO rule, LocalDateTime now) {
        String due = "DATE_ADD(issue.create_time, INTERVAL " + rule.getThresholdDays() + " DAY)";
        return jdbcTemplate.query("SELECT issue.id, issue.title, project.owner_user_id, project.name, " + due + " risk_due"
                        + " FROM channel_ai_review_issue issue"
                        + " JOIN channel_dev_repository repo ON repo.id=issue.repository_id AND repo.tenant_id=issue.tenant_id"
                        + "   AND repo.deleted=0"
                        + " JOIN channel_project project ON project.id=repo.project_id AND project.tenant_id=issue.tenant_id"
                        + "   AND project.deleted=0"
                        + " WHERE issue.tenant_id=? AND issue.deleted=0 AND project.internal=b'1'"
                        + " AND issue.severity='blocker' AND issue.status IN ('open','adopted') AND " + due + "<=?"
                        + " ORDER BY issue.id",
                (row, index) -> channelRisk(rule, now, "issue", row.getLong("id"), null, row.getLong("owner_user_id"),
                        rule.getName() + "：" + row.getString("name") + " " + row.getString("title"),
                        row.getTimestamp("risk_due").toLocalDateTime()),
                ChannelTenantContext.tenantId(), now);
    }

    private List<ChannelRiskRespVO> limitationRisks(ReminderRuleDO rule, LocalDateTime now) {
        List<ChannelRiskRespVO> result = new ArrayList<>();
        for (DebtLimitationRespVO item : limitationService.summaryAsSystem()) {
            if (item.getChannelPartyId() == null || item.getDueDate() == null || item.getOwedAmount() == null
                    || item.getOwedAmount().signum() <= 0) {
                continue;
            }
            LocalDateTime riskDue = item.getDueDate().minusDays(rule.getThresholdDays()).atStartOfDay();
            if (riskDue.isAfter(now)) {
                continue;
            }
            List<Long> owners = jdbcTemplate.queryForList("SELECT owner_user_id FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Long.class, item.getChannelPartyId(), ChannelTenantContext.tenantId());
            if (owners.isEmpty()) {
                continue;
            }
            String title = rule.getName() + "：" + item.getChannelName() + " 欠款 "
                    + item.getOwedAmount().stripTrailingZeros().toPlainString() + " 元，时效约 " + item.getDueDate() + " 到期";
            result.add(channelRisk(rule, now, "channel_party", item.getChannelPartyId(), item.getChannelPartyId(), owners.get(0),
                    title, riskDue));
        }
        return result;
    }

    private static ChannelRiskRespVO channelRisk(ReminderRuleDO rule, LocalDateTime now, String resource, Long targetId,
                                                 Long channelPartyId, Long ownerUserId, String title, LocalDateTime dueTime) {
        ChannelRiskRespVO risk = new ChannelRiskRespVO();
        risk.setRuleId(rule.getId());
        risk.setKind(rule.getKind());
        risk.setTargetType(resource);
        risk.setTargetId(targetId);
        risk.setChannelPartyId(channelPartyId);
        risk.setOwnerUserId(ownerUserId);
        risk.setTitle(title.substring(0, Math.min(200, title.length())));
        risk.setDueTime(dueTime);
        long bucket = Math.max(0, Duration.between(dueTime, now).toDays()) / Math.max(1, rule.getRepeatIntervalDays());
        risk.setDedupKey(rule.getId() + "|" + resource + "|" + targetId + "|" + dueTime + "|" + bucket);
        return risk;
    }
}
