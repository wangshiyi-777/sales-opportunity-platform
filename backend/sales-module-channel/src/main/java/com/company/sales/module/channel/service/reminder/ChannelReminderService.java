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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Slf4j
public class ChannelReminderService {
    @Resource private ReminderRuleMapper ruleMapper;
    @Resource private TaskMapper taskMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource @org.springframework.context.annotation.Lazy private ChannelDebtLimitationService limitationService;
    @Resource private ChannelRiskSnoozeService snoozeService;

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

    /** 只计算单个商机的风险（AI 跟进建议使用），避免为一个商机扫描全部数据 */
    public List<ChannelRiskRespVO> risksForOpportunity(Long opportunityId) {
        return stampFingerprint(collect(false, opportunityId));
    }

    /** 指纹统一由后端生成，前端原样回传，避免两端拼法/时间格式不一致导致静默失效 */
    private static List<ChannelRiskRespVO> stampFingerprint(List<ChannelRiskRespVO> risks) {
        risks.forEach(risk -> risk.setFingerprint(ChannelRiskSnoozeService.fingerprint(risk)));
        return risks;
    }

    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public int scan() {
        businessGuard.requirePermission("channel:task:scan");
        return doScan(businessGuard.actor().toString(), businessGuard.actor());
    }

    /**
     * 系统定时任务扫描：无登录用户，按租户执行，事件操作人记为系统(0)。
     * 由 {@code ChannelReminderJob} 经 {@code @TenantJob} 逐租户调用。
     */
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public int scanAsSystem() {
        return doScan("system", 0L);
    }

    private int doScan(String updaterLabel, Long actorUserId) {
        List<ChannelRiskRespVO> risks = collect(true, null);
        risks.sort(Comparator.comparing(ChannelRiskRespVO::getOpportunityId, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(ChannelRiskRespVO::getDedupKey));
        Set<String> keys = new HashSet<>();
        int created = 0;
        for (ChannelRiskRespVO risk : risks) {
            keys.add(risk.getDedupKey());
            if (risk.getOpportunityId() != null) {
                businessGuard.lockOpportunity(risk.getOpportunityId());
            }
            List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                    "SELECT id,status,result FROM channel_task WHERE dedup_key=? AND tenant_id=? AND deleted=0 FOR UPDATE",
                    risk.getDedupKey(), ChannelTenantContext.tenantId());
            if (!existing.isEmpty()) {
                Map<String, Object> row = existing.get(0);
                String status = String.valueOf(row.get("status"));
                if ("pending".equals(status) || "processing".equals(status)) {
                    continue;
                }
                // 用户已手动完成/取消的待办，在同一提醒周期内不再重新打开；进入下一周期会生成新的待办
                String result = row.get("result") == null ? null : String.valueOf(row.get("result"));
                if (!RESULT_AUTO_RESOLVED.equals(result) && !RESULT_FULLY_COLLECTED.equals(result)) {
                    continue;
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
                created++;
                continue;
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
                continue;
            }
            if (task.getOpportunityId() != null) {
                businessGuard.record(task.getOpportunityId(), "task", task.getId(), "create", null,
                        Map.of("kind", risk.getKind(), "targetId", risk.getTargetId()), "生成内部风险提醒", actorUserId);
            }
            created++;
        }
        List<Map<String, Object>> open = jdbcTemplate.queryForList("SELECT task.id,task.opportunity_id,task.dedup_key FROM channel_task task"
                + " JOIN channel_opportunity op ON op.id=task.opportunity_id AND op.tenant_id=task.tenant_id"
                + " WHERE task.rule_id IS NOT NULL AND task.tenant_id=? AND task.deleted=0 AND op.deleted=0"
                + " AND task.status IN ('pending','processing') AND " + businessGuard.visibility("op", true)
                + " ORDER BY task.opportunity_id",
                ChannelTenantContext.tenantId());
        for (Map<String, Object> row : open) {
            if (!keys.contains(row.get("dedup_key").toString())) {
                Long opportunityId = ((Number) row.get("opportunity_id")).longValue();
                businessGuard.lockOpportunity(opportunityId);
                Long taskId = ((Number) row.get("id")).longValue();
                jdbcTemplate.update("UPDATE channel_task SET status='cancelled',result=?,lock_version=lock_version+1,updater=?"
                        + " WHERE id=? AND tenant_id=? AND status IN ('pending','processing')", RESULT_AUTO_RESOLVED,
                        updaterLabel, taskId, ChannelTenantContext.tenantId());
                businessGuard.record(opportunityId, "task", taskId, "cancel", null, null, "自动关闭已解除或旧周期风险提醒", actorUserId);
            }
        }
        // 渠道级待办（无商机）：风险解除或进入新周期时同样自动关闭
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id,dedup_key FROM channel_task WHERE rule_id IS NOT NULL"
                + " AND opportunity_id IS NULL AND tenant_id=? AND deleted=0 AND status IN ('pending','processing')",
                ChannelTenantContext.tenantId())) {
            if (!keys.contains(row.get("dedup_key").toString())) {
                jdbcTemplate.update("UPDATE channel_task SET status='cancelled',result=?,lock_version=lock_version+1,updater=?"
                        + " WHERE id=? AND tenant_id=? AND status IN ('pending','processing')", RESULT_AUTO_RESOLVED,
                        updaterLabel, ((Number) row.get("id")).longValue(), ChannelTenantContext.tenantId());
            }
        }
        log.info("[scan][租户({}) 风险扫描完成，创建或重新激活 {} 条待办]", ChannelTenantContext.tenantId(), created);
        return created;
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeTaskStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:task:update");
        TaskDO observed = taskMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(TASK_NOT_EXISTS);
        }
        if (observed.getOpportunityId() != null) {
            businessGuard.lockOpportunity(observed.getOpportunityId());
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

    private List<ChannelRiskRespVO> collect(boolean write, Long opportunityId) {
        LocalDateTime now = LocalDateTime.now();
        List<ChannelRiskRespVO> risks = new ArrayList<>();
        for (ReminderRuleDO rule : ruleMapper.selectList()) {
            if (!Boolean.TRUE.equals(rule.getEnabled())) {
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
                        risks.addAll(promiseRisks(rule, now));
                    }
                    continue;
                }
                case "debt_limitation" -> {
                    // 53 渠道级：诉讼时效临近，起算日与「诉讼时效」页同一算法（阈值=提前天数）
                    if (opportunityId == null) {
                        risks.addAll(limitationRisks(rule, now));
                    }
                    continue;
                }
                case "payable_due" -> {
                    // 35 背靠背应付：项目回款已够付这笔应付，提醒安排付款（有约定付款日的提前阈值天数）
                    resource = "payable"; table = "payable";
                    select = "payable.id,op.owner_user_id,payable.payee";
                    joins = " JOIN channel_payable payable ON payable.opportunity_id=op.id AND payable.tenant_id=op.tenant_id";
                    condition = "payable.deleted=0 AND payable.status='open'"
                            + " AND payable.amount<=(SELECT COALESCE(SUM(r.amount),0) FROM channel_receipt r WHERE r.opportunity_id=op.id"
                            + " AND r.tenant_id=op.tenant_id AND r.deleted=0 AND r.status='confirmed')";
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
                    select = "contract.id,contract.owner_user_id,contract.name";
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
                case "overdue_receivable" -> {
                    resource = "receivable_plan"; table = "plan";
                    select = "plan.id,plan.owner_user_id,plan.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id"
                            + " JOIN channel_receivable_plan plan ON plan.contract_id=contract.id AND plan.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.kind='own' AND contract.status IN ('signed','terminated')"
                            + " AND plan.deleted=0 AND plan.status='active'"
                            + " AND plan.amount>(SELECT COALESCE(SUM(allocation.amount),0) FROM channel_receipt_allocation allocation"
                            + " WHERE allocation.receivable_plan_id=plan.id AND allocation.tenant_id=op.tenant_id AND allocation.deleted=0 AND allocation.status='active')";
                    due = "DATE_ADD(plan.due_date,INTERVAL " + (days + 1) + " DAY)";
                }
                case "unconfirmed_change" -> {
                    resource = "change"; table = "change_record";
                    select = "change_record.id,change_record.owner_user_id,change_record.title";
                    joins = " JOIN channel_project project ON project.opportunity_id=op.id AND project.tenant_id=op.tenant_id"
                            + " JOIN channel_change change_record ON change_record.project_id=project.id AND change_record.tenant_id=op.tenant_id";
                    condition = "project.deleted=0 AND change_record.deleted=0 AND change_record.status IN ('draft','assessing','pending_confirmation')";
                    due = "DATE_ADD(change_record.requested_time,INTERVAL " + days + " DAY)";
                }
                case "signed_not_invoiced" -> {
                    // 17 本方合同已签署，但该合同下没有已开票记录（阈值从签署日起算）
                    resource = "invoice"; table = "contract";
                    select = "contract.id,contract.owner_user_id,contract.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.kind='own' AND contract.status IN ('signed','terminated')"
                            + " AND contract.signed_date IS NOT NULL"
                            + " AND NOT EXISTS(SELECT 1 FROM channel_invoice invoice WHERE invoice.contract_id=contract.id"
                            + " AND invoice.tenant_id=op.tenant_id AND invoice.deleted=0)";
                    due = "DATE_ADD(contract.signed_date,INTERVAL " + days + " DAY)";
                }
                case "invoiced_not_received" -> {
                    // 17 已有开票，但开票金额未被核销收回（阈值从开票日起算）
                    resource = "invoice"; table = "invoice";
                    select = "invoice.id,invoice.owner_user_id,invoice.code";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id"
                            + " JOIN channel_receivable_plan plan ON plan.contract_id=contract.id AND plan.tenant_id=op.tenant_id"
                            + " JOIN channel_invoice invoice ON invoice.receivable_plan_id=plan.id AND invoice.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.kind='own' AND contract.status IN ('signed','terminated')"
                            + " AND plan.deleted=0 AND invoice.deleted=0 AND invoice.status='issued'"
                            + " AND invoice.amount>COALESCE((SELECT SUM(allocation.amount) FROM channel_receipt_allocation allocation"
                            + " WHERE allocation.receivable_plan_id=plan.id AND allocation.tenant_id=op.tenant_id"
                            + " AND allocation.deleted=0 AND allocation.status='active'),0)";
                    due = "DATE_ADD(invoice.issued_date,INTERVAL " + days + " DAY)";
                }
                case "accepted_not_invoiced" -> {
                    // 任何已完成里程碑对应的应收分期还没开足票（什么时候该开票由应收计划的触发依据决定）
                    resource = "receivable_plan"; table = "plan";
                    select = "plan.id,plan.owner_user_id,plan.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id AND contract.deleted=0"
                            + " JOIN channel_receivable_plan plan ON plan.contract_id=contract.id AND plan.tenant_id=op.tenant_id"
                            + " JOIN channel_acceptance acceptance ON acceptance.id=plan.acceptance_id AND acceptance.tenant_id=op.tenant_id AND acceptance.deleted=0";
                    condition = "acceptance.status='passed' AND plan.deleted=0 AND plan.status='active' AND plan.trigger_type='milestone'"
                            + " AND plan.amount>COALESCE((SELECT SUM(invoice.amount) FROM channel_invoice invoice"
                            + " WHERE invoice.receivable_plan_id=plan.id AND invoice.tenant_id=op.tenant_id"
                            + " AND invoice.deleted=0 AND invoice.status='issued'),0)";
                    due = "COALESCE(plan.due_date, DATE(acceptance.completed_time), DATE(acceptance.update_time))";
                }
                case "dev_stale" -> {
                    // 交付中的定开项目超过阈值天数没有提交（还没挂仓库、或一次提交都没有，也算停滞）
                    resource = "project"; table = "project";
                    select = "project.id,op.owner_user_id,project.name";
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
                    select = "issue.id,op.owner_user_id,issue.title";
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
                    select = "contract.id,contract.owner_user_id,contract.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.annual=b'1' AND contract.status IN ('signed','terminated')"
                            + " AND contract.end_date IS NOT NULL AND contract.end_date>=CURRENT_DATE";
                    due = "DATE_SUB(contract.end_date,INTERVAL " + days + " DAY)";
                }
                case "milestone_due" -> {
                    // 里程碑快到期：计划日期前 N 天仍未完成（阈值=提前天数）
                    resource = "acceptance"; table = "acceptance";
                    select = "acceptance.id,op.owner_user_id,"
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
                    select = "acceptance.id,op.owner_user_id,"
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
                risk.setTitle(title.substring(0, Math.min(200, title.length())));
                risk.setOpportunityId(row.getLong("opportunity_id"));
                risk.setDueTime(row.getTimestamp("risk_due").toLocalDateTime());
                risk.setRuleId(rule.getId());
                risk.setKind(rule.getKind());
                risk.setTargetType(resource);
                long bucket = Math.max(0, Duration.between(risk.getDueTime(), now).toDays()) / rule.getRepeatIntervalDays();
                risk.setDedupKey(rule.getId() + "|" + resource + "|" + risk.getTargetId() + "|" + risk.getDueTime() + "|" + bucket);
                return risk;
            }, ChannelTenantContext.tenantId(), now));
        }
        // 待办箱按紧急程度：到期越早越靠前（已逾期的在最前）
        risks.sort(Comparator.comparing(ChannelRiskRespVO::getDueTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return risks;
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
