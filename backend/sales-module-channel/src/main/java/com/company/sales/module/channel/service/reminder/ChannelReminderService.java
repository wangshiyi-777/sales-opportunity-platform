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

    /** 系统自动关闭待办时写入的结果；只有这类待办在风险复现时会被重新激活 */
    static final String RESULT_AUTO_RESOLVED = "风险已解除或已生成新的提醒周期";
    static final String RESULT_FULLY_COLLECTED = "应收已全部核销";

    public List<ChannelRiskRespVO> getRisks() {
        businessGuard.requirePermission("channel:task:query");
        return collect(false, null);
    }

    /** 供经营看板使用：不做权限校验，由调用方（看板接口）校验自身权限 */
    public List<ChannelRiskRespVO> risksForDashboard() {
        return collect(false, null);
    }

    /** 只计算单个商机的风险（AI 跟进建议使用），避免为一个商机扫描全部数据 */
    public List<ChannelRiskRespVO> risksForOpportunity(Long opportunityId) {
        return collect(false, opportunityId);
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
        risks.sort(Comparator.comparing(ChannelRiskRespVO::getOpportunityId).thenComparing(ChannelRiskRespVO::getDedupKey));
        Set<String> keys = new HashSet<>();
        int created = 0;
        for (ChannelRiskRespVO risk : risks) {
            keys.add(risk.getDedupKey());
            businessGuard.lockOpportunity(risk.getOpportunityId());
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
                businessGuard.record(risk.getOpportunityId(), "task", taskId, "reopen", null,
                        Map.of("kind", risk.getKind(), "targetId", risk.getTargetId()), "风险复现，重新激活内部风险提醒", actorUserId);
                created++;
                continue;
            }
            TaskDO task = new TaskDO();
            task.setOpportunityId(risk.getOpportunityId());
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
            businessGuard.record(task.getOpportunityId(), "task", task.getId(), "create", null,
                    Map.of("kind", risk.getKind(), "targetId", risk.getTargetId()), "生成内部风险提醒", actorUserId);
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
        businessGuard.lockOpportunity(observed.getOpportunityId());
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
        businessGuard.record(current.getOpportunityId(), "task", current.getId(), "change_status",
                Map.of("status", current.getStatus()), Map.of("status", request.getStatus()), "记录内部待办处理结果");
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
                case "annual_fee" -> {
                    // 18 按年合同临近到期（阈值=提前天数），提醒续签与开票
                    resource = "contract"; table = "contract";
                    select = "contract.id,contract.owner_user_id,contract.name";
                    joins = " JOIN channel_contract contract ON contract.opportunity_id=op.id AND contract.tenant_id=op.tenant_id";
                    condition = "contract.deleted=0 AND contract.annual=b'1' AND contract.status IN ('signed','terminated')"
                            + " AND contract.end_date IS NOT NULL AND contract.end_date>=CURRENT_DATE";
                    due = "DATE_SUB(contract.end_date,INTERVAL " + days + " DAY)";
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
        return risks;
    }
}
