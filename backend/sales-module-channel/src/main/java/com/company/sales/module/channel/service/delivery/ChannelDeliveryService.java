package com.company.sales.module.channel.service.delivery;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceResultReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceSaveReqVO;
import com.company.sales.module.channel.controller.admin.change.vo.ChangeDraftReqVO;
import com.company.sales.module.channel.controller.admin.changeitem.vo.ChangeItemSaveReqVO;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.project.vo.ProjectSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import com.company.sales.module.channel.dal.dataobject.change.ChangeDO;
import com.company.sales.module.channel.dal.dataobject.changeitem.ChangeItemDO;
import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import com.company.sales.module.channel.dal.dataobject.projectscope.ProjectScopeDO;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import com.company.sales.module.channel.dal.mysql.acceptance.AcceptanceMapper;
import com.company.sales.module.channel.dal.mysql.change.ChangeMapper;
import com.company.sales.module.channel.dal.mysql.changeitem.ChangeItemMapper;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.dal.mysql.projectscope.ProjectScopeMapper;
import com.company.sales.module.channel.dal.mysql.solutionitem.SolutionItemMapper;
import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ChannelDeliveryService {
    @Resource private ProjectMapper projectMapper;
    @Resource private ProjectScopeMapper scopeMapper;
    @Resource private ChangeMapper changeMapper;
    @Resource private ChangeItemMapper changeItemMapper;
    @Resource private AcceptanceMapper acceptanceMapper;
    @Resource private SolutionVersionMapper solutionMapper;
    @Resource private SolutionItemMapper solutionItemMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public Long createProject(ProjectSaveReqVO request) {
        businessGuard.requirePermission("channel:project:create");
        businessGuard.lockOpportunity(request.getOpportunityId());
        validateProject(request);
        var solution = solutionMapper.selectForUpdate(request.getBaselineSolutionVersionId());
        if (solution == null || !"confirmed".equals(solution.getStatus()) || !Objects.equals(solution.getOpportunityId(), request.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        ProjectDO project = BeanUtils.toBean(request, ProjectDO.class);
        project.setId(null);
        project.setStatus("planned");
        project.setActualStartDate(null);
        project.setActualEndDate(null);
        project.setLockVersion(0);
        projectMapper.insert(project);
        List<SolutionItemDO> items = solutionItemMapper.selectList(new LambdaQueryWrapperX<SolutionItemDO>()
                .eq(SolutionItemDO::getSolutionVersionId, solution.getId()));
        if (items.isEmpty()) {
            throw exception(INVALID_CONFIGURATION);
        }
        for (SolutionItemDO item : items) {
            addScope(project.getId(), "solution", item.getId(), item.getName(), item.getDescription(), item.getAcceptanceCriteria());
        }
        businessGuard.record(project.getOpportunityId(), "project", project.getId(), "create", null,
                Map.of("baselineSolutionVersionId", solution.getId()), "按已确认方案建立交付范围");
        return project.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateProject(ProjectSaveReqVO request) {
        businessGuard.requirePermission("channel:project:update");
        ProjectDO current = lockProject(request.getId());
        if (!Objects.equals(current.getOpportunityId(), request.getOpportunityId())
                || !Objects.equals(current.getBaselineSolutionVersionId(), request.getBaselineSolutionVersionId())
                || Set.of("accepted", "closed", "cancelled").contains(current.getStatus())
                || (current.getOwnContractId() != null && !Objects.equals(current.getOwnContractId(), request.getOwnContractId()))) {
            throw exception(INVALID_STATE);
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        validateProject(request);
        if (projectMapper.update(null, new LambdaUpdateWrapper<ProjectDO>().eq(ProjectDO::getId, current.getId())
                .eq(ProjectDO::getLockVersion, expected).set(ProjectDO::getName, request.getName())
                .set(ProjectDO::getOwnContractId, request.getOwnContractId()).set(ProjectDO::getOwnerUserId, request.getOwnerUserId())
                .set(ProjectDO::getPlannedStartDate, request.getPlannedStartDate()).set(ProjectDO::getPlannedEndDate, request.getPlannedEndDate())
                .set(ProjectDO::getRemark, request.getRemark()).set(ProjectDO::getLockVersion, expected + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "project", current.getId(), "update", null, null, "更新项目资料或绑定本方合同");
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeProjectStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:project:change-status");
        ProjectDO current = lockProject(request.getId());
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        String target = request.getStatus();
        boolean allowed = switch (current.getStatus()) {
            case "planned" -> Set.of("delivering", "cancelled").contains(target);
            case "delivering" -> Set.of("accepting", "cancelled").contains(target);
            case "accepting" -> Set.of("delivering", "accepted", "cancelled").contains(target);
            case "accepted" -> "closed".equals(target);
            default -> false;
        };
        if (!allowed) {
            throw exception(INVALID_STATE);
        }
        if (Set.of("accepted", "closed").contains(target)) {
            Long accepted = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND tenant_id=?"
                    + " AND deleted=0 AND kind='final' AND status='passed'", Long.class, current.getId(), tenant());
            Long pending = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_change WHERE project_id=? AND tenant_id=?"
                    + " AND deleted=0 AND status IN ('draft','assessing','pending_confirmation','confirmed')", Long.class, current.getId(), tenant());
            if (accepted == null || accepted == 0 || pending != null && pending > 0) {
                throw exception(INVALID_STATE);
            }
        }
        if (Set.of("cancelled", "delivering").contains(target) && "accepting".equals(current.getStatus())
                && (request.getReason() == null || request.getReason().isBlank())) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if ("cancelled".equals(target) && (request.getReason() == null || request.getReason().isBlank())) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        boolean rollbackFromAccepting = "delivering".equals(target) && "accepting".equals(current.getStatus());
        ProjectDO update = new ProjectDO();
        update.setStatus(target);
        update.setLockVersion(expected + 1);
        if ("delivering".equals(target) && current.getActualStartDate() == null) {
            update.setActualStartDate(LocalDate.now());
        }
        if ("accepted".equals(target)) {
            update.setActualEndDate(LocalDate.now());
        }
        if (projectMapper.update(update, new LambdaUpdateWrapper<ProjectDO>().eq(ProjectDO::getId, current.getId())
                .eq(ProjectDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if (rollbackFromAccepting) {
            // 终验失效时，同步撤回由该验收触发、尚未核销的应收到期日，避免继续产生逾期提醒
            int reset = jdbcTemplate.update("UPDATE channel_receivable_plan plan SET plan.due_date=NULL, plan.lock_version=plan.lock_version+1, plan.updater=?"
                    + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.trigger_type='acceptance'"
                    + " AND plan.acceptance_id IN (SELECT acceptance.id FROM (SELECT id FROM channel_acceptance WHERE project_id=? AND tenant_id=?"
                    + " AND deleted=0 AND kind='final' AND status='passed') acceptance)"
                    + " AND NOT EXISTS (SELECT 1 FROM channel_receipt_allocation allocation WHERE allocation.receivable_plan_id=plan.id"
                    + " AND allocation.tenant_id=plan.tenant_id AND allocation.deleted=0 AND allocation.status='active')",
                    actorText(), tenant(), current.getId(), tenant());
            if (reset > 0) {
                businessGuard.record(current.getOpportunityId(), "project", current.getId(), "reset_receivable", null,
                        Map.of("count", reset), "终验失效，撤回验收触发的应收到期日");
            }
            int invalidated = jdbcTemplate.update("UPDATE channel_acceptance SET status='pending', confirmed_by=NULL,"
                            + " confirmed_time=NULL, confirmed_contact_id=NULL, completed_time=NULL, updater=?"
                            + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND kind='final' AND status='passed'",
                    actorText(), current.getId(), tenant());
            if (invalidated > 0) {
                businessGuard.record(current.getOpportunityId(), "project", current.getId(), "invalidate_acceptance",
                        Map.of("status", "passed"), Map.of("status", "pending"), "项目回退交付中，终验结果失效需重新确认");
                log.info("[changeProjectStatus][项目({}) 回退 delivering，失效 {} 条已通过终验]", current.getId(), invalidated);
            }
        }
        log.info("[changeProjectStatus][项目({}) 商机({}) 状态 {} -> {}]", current.getId(), current.getOpportunityId(),
                current.getStatus(), target);
        businessGuard.record(current.getOpportunityId(), "project", current.getId(), "change_status",
                Map.of("status", current.getStatus()), Map.of("status", target, "reason", Objects.toString(request.getReason(), "")), "项目交付状态变更");
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveChangeDraft(ChangeDraftReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:change:create" : "channel:change:update");
        ProjectDO project = lockProject(request.getProjectId());
        if (Set.of("accepted", "closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        basicDataGuard.validateOwner(request.getOwnerUserId());
        businessGuard.contact(request.getRequestedContactId(), project.getOpportunityId());
        ChangeDO savedChange = request.getId() == null ? null : changeMapper.selectById(request.getId());
        businessGuard.attachments(request.getAttachmentFileIds(), savedChange == null ? null : savedChange.getAttachmentFileIds());
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw exception(INVALID_CONFIGURATION);
        }
        Set<Long> originals = new HashSet<>();
        for (ChangeItemSaveReqVO item : request.getItems()) {
            validateChangeItem(item.getAction(), item.getOriginalScopeId(), project.getId());
            if (item.getOriginalScopeId() != null && !originals.add(item.getOriginalScopeId())) {
                throw exception(INVALID_REFERENCE);
            }
            if (item.getEstimatedDaysDelta() != null
                    && (item.getEstimatedDaysDelta().abs().compareTo(new BigDecimal("99999999.99")) > 0
                    || item.getEstimatedDaysDelta().stripTrailingZeros().scale() > 2)) {
                throw exception(INVALID_AMOUNT);
            }
        }
        for (BigDecimal delta : new BigDecimal[]{request.getOurCostDelta(), request.getSettlementQuoteDelta(), request.getExternalQuoteDelta()}) {
            if (delta != null) {
                businessGuard.amount(delta.abs(), false);
            }
        }
        ChangeDO change = BeanUtils.toBean(request, ChangeDO.class);
        change.setAssessedBy(null);
        change.setAssessedTime(null);
        change.setConfirmedBy(null);
        change.setConfirmedContactId(null);
        change.setConfirmedTime(null);
        change.setConfirmationEvidence(null);
        if (request.getId() == null) {
            change.setStatus("draft");
            change.setLockVersion(0);
            changeMapper.insert(change);
        } else {
            ChangeDO current = changeMapper.selectForUpdate(request.getId());
            if (current == null || !Objects.equals(current.getProjectId(), project.getId())
                    || !Set.of("draft", "assessing").contains(current.getStatus())) {
                throw exception(INVALID_STATE);
            }
            int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
            change.setStatus(current.getStatus());
            change.setLockVersion(expected + 1);
            if (changeMapper.update(change, new LambdaUpdateWrapper<ChangeDO>().eq(ChangeDO::getId, current.getId())
                    .eq(ChangeDO::getLockVersion, expected)) != 1) {
                throw exception(VERSION_CONFLICT);
            }
        }
        jdbcTemplate.update("UPDATE channel_change_item SET deleted=1 WHERE change_id=? AND tenant_id=?", change.getId(), tenant());
        for (int index = 0; index < request.getItems().size(); index++) {
            ChangeItemSaveReqVO item = request.getItems().get(index);
            jdbcTemplate.update("INSERT INTO channel_change_item(change_id,item_no,action,original_scope_id,name,description,acceptance_criteria,"
                    + "estimated_days_delta,tenant_id,creator,updater) VALUES(?,?,?,?,?,?,?,?,?,?,?)"
                    + " ON DUPLICATE KEY UPDATE action=?,original_scope_id=?,name=?,description=?,acceptance_criteria=?,estimated_days_delta=?,deleted=0,updater=?",
                    change.getId(), index + 1, item.getAction(), item.getOriginalScopeId(), item.getName(), item.getDescription(),
                    item.getAcceptanceCriteria(), item.getEstimatedDaysDelta(), tenant(), actorText(), actorText(), item.getAction(), item.getOriginalScopeId(),
                    item.getName(), item.getDescription(), item.getAcceptanceCriteria(), item.getEstimatedDaysDelta(), actorText());
        }
        businessGuard.record(project.getOpportunityId(), "change", change.getId(), "save_draft", null,
                Map.of("projectId", project.getId(), "itemCount", request.getItems().size()), "保存变更及评估草稿");
        return change.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeChangeStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:change:change-status");
        ChangeDO observed = changeMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(CHANGE_NOT_EXISTS);
        }
        ProjectDO project = lockProject(observed.getProjectId());
        ChangeDO current = changeMapper.selectForUpdate(request.getId());
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        boolean allowed = switch (current.getStatus()) {
            case "draft" -> Set.of("assessing", "cancelled").contains(request.getStatus());
            case "assessing" -> Set.of("pending_confirmation", "cancelled").contains(request.getStatus());
            case "pending_confirmation" -> Set.of("confirmed", "rejected", "cancelled").contains(request.getStatus());
            case "confirmed" -> "implemented".equals(request.getStatus());
            default -> false;
        };
        if (!allowed || Set.of("accepted", "closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if ("confirmed".equals(request.getStatus()) && "accepting".equals(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        ChangeDO update = new ChangeDO();
        update.setStatus(request.getStatus());
        update.setLockVersion(expected + 1);
        if ("pending_confirmation".equals(request.getStatus())) {
            if (current.getImpactSummary() == null || current.getImpactSummary().isBlank()) {
                throw exception(CONFIRMATION_REQUIRED);
            }
            update.setAssessedBy(businessGuard.actor());
            update.setAssessedTime(LocalDateTime.now());
        }
        if (Set.of("confirmed", "rejected", "cancelled").contains(request.getStatus())) {
            String evidence = request.getConfirmationEvidence() == null ? request.getReason() : request.getConfirmationEvidence();
            if (evidence == null || evidence.isBlank()) {
                throw exception(CONFIRMATION_REQUIRED);
            }
            businessGuard.contact(request.getConfirmedContactId(), project.getOpportunityId());
            update.setConfirmedBy(businessGuard.actor());
            update.setConfirmedTime(LocalDateTime.now());
            update.setConfirmedContactId(request.getConfirmedContactId());
            update.setConfirmationEvidence(evidence);
        }
        if ("confirmed".equals(request.getStatus())) {
            List<ChangeItemDO> items = changeItemMapper.selectList(new LambdaQueryWrapperX<ChangeItemDO>().eq(ChangeItemDO::getChangeId, current.getId()));
            if (items.isEmpty()) {
                throw exception(INVALID_CONFIGURATION);
            }
            for (ChangeItemDO item : items) {
                validateChangeItem(item.getAction(), item.getOriginalScopeId(), project.getId());
                if (item.getOriginalScopeId() != null) {
                    jdbcTemplate.update("UPDATE channel_project_scope SET status='removed',updater=? WHERE id=? AND tenant_id=? AND status='active'",
                            actorText(), item.getOriginalScopeId(), tenant());
                }
                if (!"remove".equals(item.getAction())) {
                    addScope(project.getId(), "change", item.getId(), item.getName(), item.getDescription(), item.getAcceptanceCriteria());
                }
            }
        }
        if (changeMapper.update(update, new LambdaUpdateWrapper<ChangeDO>().eq(ChangeDO::getId, current.getId()).eq(ChangeDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(project.getOpportunityId(), "change", current.getId(), "change_status",
                Map.of("status", current.getStatus()), Map.of("status", request.getStatus()), "记录变更评估与外部确认");
        log.info("[changeChangeStatus][变更({}) 项目({}) 状态 {} -> {}]", current.getId(), project.getId(),
                current.getStatus(), request.getStatus());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createAcceptance(AcceptanceSaveReqVO request) {
        businessGuard.requirePermission("channel:acceptance:create");
        ProjectDO project = lockProject(request.getProjectId());
        if (Set.of("accepted", "closed", "cancelled").contains(project.getStatus())
                || !Set.of("milestone", "final").contains(request.getKind())
                || (request.getStatus() != null && !"pending".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        AcceptanceDO acceptance = BeanUtils.toBean(request, AcceptanceDO.class);
        acceptance.setId(null);
        acceptance.setStatus("pending");
        acceptance.setConfirmedBy(null);
        acceptance.setConfirmedContactId(null);
        acceptance.setCompletedTime(null);
        acceptance.setResult(null);
        businessGuard.attachments(request.getAttachmentFileIds());
        acceptanceMapper.insert(acceptance);
        businessGuard.record(project.getOpportunityId(), "acceptance", acceptance.getId(), "create", null,
                Map.of("kind", request.getKind()), "创建验收记录");
        return acceptance.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void recordAcceptanceResult(AcceptanceResultReqVO request) {
        businessGuard.requirePermission("channel:acceptance:confirm");
        AcceptanceDO observed = acceptanceMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(ACCEPTANCE_NOT_EXISTS);
        }
        ProjectDO project = lockProject(observed.getProjectId());
        AcceptanceDO current = acceptanceMapper.selectForUpdate(request.getId());
        if (!"pending".equals(current.getStatus()) || !Set.of("passed", "failed").contains(request.getStatus())
                || Set.of("closed", "cancelled", "accepted").contains(project.getStatus())
                || ("final".equals(current.getKind()) && !"accepting".equals(project.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        businessGuard.contact(request.getConfirmedContactId(), project.getOpportunityId());
        businessGuard.attachments(request.getAttachmentFileIds(), current.getAttachmentFileIds());
        AcceptanceDO update = new AcceptanceDO();
        update.setStatus(request.getStatus());
        update.setResult(request.getResult());
        update.setConfirmedBy(businessGuard.actor());
        update.setConfirmedContactId(request.getConfirmedContactId());
        update.setCompletedTime(LocalDateTime.now());
        update.setAttachmentFileIds(request.getAttachmentFileIds());
        if (acceptanceMapper.update(update, new LambdaUpdateWrapper<AcceptanceDO>().eq(AcceptanceDO::getId, current.getId())
                .eq(AcceptanceDO::getStatus, "pending")) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if ("passed".equals(request.getStatus())) {
            // 验收触发的应收：优先使用本次指定的付款到期日，否则 = 验收日 + 计划账期天数
            int triggered = jdbcTemplate.update("UPDATE channel_receivable_plan SET due_date=COALESCE(?, DATE_ADD(CURRENT_DATE, INTERVAL COALESCE(payment_term_days,0) DAY)),"
                    + "lock_version=lock_version+1,updater=?"
                    + " WHERE acceptance_id=? AND tenant_id=? AND deleted=0 AND status='active' AND due_date IS NULL",
                    request.getPaymentDueDate(), actorText(), current.getId(), tenant());
            if (triggered > 0) {
                businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "trigger_receivable", null,
                        Map.of("count", triggered), "验收通过触发应收计划到期日");
            }
        }
        businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "confirm",
                Map.of("status", "pending"), Map.of("status", request.getStatus(), "result", request.getResult()), "记录验收结果");
    }

    private ProjectDO lockProject(Long id) {
        ProjectDO observed = id == null ? null : projectMapper.selectById(id);
        if (observed == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        if (observed.getOwnContractId() != null) {
            contractMapper.selectForUpdate(observed.getOwnContractId());
        }
        ProjectDO current = projectMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return current;
    }

    private void validateProject(ProjectSaveReqVO request) {
        basicDataGuard.validateOwner(request.getOwnerUserId());
        if (request.getPlannedStartDate() != null && request.getPlannedEndDate() != null
                && request.getPlannedEndDate().isBefore(request.getPlannedStartDate())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getOwnContractId() != null) {
            var contract = contractMapper.selectForUpdate(request.getOwnContractId());
            if (contract == null || !"own".equals(contract.getKind()) || "void".equals(contract.getStatus())
                    || !Objects.equals(contract.getOpportunityId(), request.getOpportunityId())) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    private void validateChangeItem(String action, Long originalId, Long projectId) {
        if (!Set.of("add", "modify", "remove").contains(action) || ("add".equals(action) != (originalId == null))) {
            throw exception(INVALID_REFERENCE);
        }
        if (originalId != null) {
            ProjectScopeDO scope = scopeMapper.selectById(originalId);
            if (scope == null || !Objects.equals(scope.getProjectId(), projectId)) {
                throw exception(INVALID_REFERENCE);
            }
            if (!"active".equals(scope.getStatus())) {
                throw exception(CHANGE_SCOPE_CONFLICT);
            }
        }
    }

    private void addScope(Long projectId, String source, Long itemId, String name, String description, String criteria) {
        ProjectScopeDO scope = new ProjectScopeDO();
        scope.setProjectId(projectId);
        scope.setSourceType(source);
        scope.setSourceItemId(itemId);
        scope.setName(name);
        scope.setDescription(description);
        scope.setAcceptanceCriteria(criteria);
        scope.setStatus("active");
        scope.setConfirmedBy(businessGuard.actor());
        scope.setConfirmedTime(LocalDateTime.now());
        scopeMapper.insert(scope);
    }

    private Long tenant() { return ChannelTenantContext.tenantId(); }
    private String actorText() { return businessGuard.actor().toString(); }
}
