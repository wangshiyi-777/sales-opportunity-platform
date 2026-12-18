package com.company.sales.module.channel.service.delivery;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceResultReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceSaveReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneCompleteReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneReopenReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneReorderReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneUpdateReqVO;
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
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;

import com.company.sales.framework.tenant.core.context.TenantContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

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
    @Resource @org.springframework.context.annotation.Lazy
    private com.company.sales.module.channel.service.dev.ChannelDevRepoMatchService devMatchService;

    /**
     * 转项目后重推仓库推荐用的后台线程池：单线程守护线程、队列有界，满了只记日志，绝不阻塞转项目。
     * 任务由事务提交后触发，运行前重新设置租户、运行后清理。
     */
    private static final ExecutorService RESUGGEST_EXECUTOR = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(100),
            runnable -> {
                Thread thread = new Thread(runnable, "dev-resuggest");
                thread.setDaemon(true);
                return thread;
            },
            (runnable, executor) -> log.warn("[resuggestDevRepositories][重推仓库推荐任务队列已满，丢弃本次]"));

    @Resource private com.company.sales.module.channel.service.pnl.ChannelProjectPnlService projectPnlService;
    @Resource private com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService priceEvidenceService;
    @Resource private com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper opportunityMapper;

    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long setupProject(com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO request) {
        businessGuard.requirePermission("channel:project:assign");
        businessGuard.lockOpportunity(request.opportunityId());
        basicDataGuard.validateOwner(request.ownerUserId());
        var contract = contractMapper.selectForUpdate(request.ownContractId());
        if (contract == null || !"own".equals(contract.getKind()) || !"signed".equals(contract.getStatus())
                || !Objects.equals(contract.getOpportunityId(), request.opportunityId()) || contract.getSignedDate() == null) {
            throw exception(INVALID_REFERENCE);
        }
        var projects = projectMapper.selectList(new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getOpportunityId, request.opportunityId()).orderByAsc(ProjectDO::getId));
        ProjectDO project = projects.stream().filter(p -> Objects.equals(p.getOwnContractId(), contract.getId())).findFirst()
                .orElseGet(() -> projects.stream().filter(p -> p.getOwnContractId() == null).findFirst().orElse(null));
        if (project == null) {
            var opportunityName = jdbcTemplate.queryForObject("SELECT name FROM channel_opportunity WHERE id=? AND tenant_id=?",
                    String.class, request.opportunityId(), tenant());
            project = insertProject(request.opportunityId(), opportunityName, request.ownerUserId(),
                    contract.getId(), request.needDev(), "convert");
        } else {
            project = projectMapper.selectForUpdate(project.getId());
        }
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        String note = request.paymentHandoverNote().trim();
        if (!Objects.equals(project.getOwnContractId(), contract.getId())
                || !Objects.equals(project.getOwnerUserId(), request.ownerUserId())
                || !Objects.equals(project.getNeedDev(), request.needDev())
                || project.getBudgetManDays() == null || project.getBudgetManDays().compareTo(request.budgetManDays()) != 0
                || !Objects.equals(project.getPaymentHandoverNote(), note)) {
            ProjectDO update = new ProjectDO();
            update.setId(project.getId());
            update.setOwnContractId(contract.getId());
            update.setOwnerUserId(request.ownerUserId());
            update.setNeedDev(request.needDev());
            update.setBudgetManDays(request.budgetManDays());
            update.setPaymentHandoverNote(note);
            update.setLockVersion(project.getLockVersion() + 1);
            projectMapper.updateById(update);
            businessGuard.record(project.getOpportunityId(), "project", project.getId(), "setup", null,
                    Map.of("ownerUserId", request.ownerUserId()), "立项派单并交接付款条款");
        }
        Long milestoneCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND tenant_id=? AND deleted=0",
                Long.class, project.getId(), tenant());
        if (milestoneCount != null && milestoneCount == 0) {
            LocalDate baseDate = request.baseDate() == null ? contract.getSignedDate() : request.baseDate();
            if (request.steps() != null && !request.steps().isEmpty()) {
                generateMilestones(project.getId(), com.company.sales.framework.common.util.json.JsonUtils.toJsonString(request.steps()), baseDate);
            } else {
                // 模板里中间某步没写天数：从这步起后面都不排计划日期（见 generateMilestones）。
                // 立项时当场点出来，别让 PM 以为里程碑都排好了、后面才发现全无日期。
                int gapIndex = firstStepWithoutDays(request.milestoneTemplateId());
                if (gapIndex > 0) {
                    throw new com.company.sales.framework.common.exception.ServiceException(
                            com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                            "里程碑模板第 " + gapIndex + " 步没写天数，从这一步起后面的计划日期都排不出来；请先补齐模板，或在派单里直接写步骤。");
                }
                generateMilestones(project.getId(), request.milestoneTemplateId());
                jdbcTemplate.update("UPDATE channel_acceptance SET planned_date=DATE_ADD(?,INTERVAL offset_days DAY)"
                                + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND offset_days IS NOT NULL",
                        baseDate, project.getId(), tenant());
            }
        }
        // 立项即带入交付范围：该商机若有「已确认方案」，把功能明细一次性写进范围基线，
        // PM 不需要再手敲一遍。已有范围（含变更后的）不动，保持幂等。
        syncScopeFromConfirmedSolution(project.getId(), request.opportunityId());
        return project.getId();
    }

    /**
     * 按该商机最新一份「已确认方案」把功能明细写入交付范围（仅当项目还没有任何有效范围时）。
     *
     * @return 写入条数；无确认方案或已有范围时返回 0
     */
    @Transactional(rollbackFor = Exception.class)
    public int syncScopeFromConfirmedSolution(Long projectId, Long opportunityId) {
        Long existing = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_project_scope"
                + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND status='active'", Long.class, projectId, tenant());
        if (existing != null && existing > 0) {
            return 0;
        }
        List<SolutionVersionDO> versions = solutionMapper.selectList(new LambdaQueryWrapperX<SolutionVersionDO>()
                .eq(SolutionVersionDO::getOpportunityId, opportunityId)
                .eq(SolutionVersionDO::getStatus, "confirmed")
                .orderByDesc(SolutionVersionDO::getVersionNo));
        if (versions.isEmpty()) {
            return 0;
        }
        List<SolutionItemDO> items = solutionItemMapper.selectList(new LambdaQueryWrapperX<SolutionItemDO>()
                .eq(SolutionItemDO::getSolutionVersionId, versions.get(0).getId())
                .orderByAsc(SolutionItemDO::getItemNo));
        int created = 0;
        for (SolutionItemDO item : items) {
            addScope(projectId, "solution", item.getId(), item.getName(), item.getDescription(), item.getAcceptanceCriteria());
            created++;
        }
        if (created > 0) {
            businessGuard.record(opportunityId, "project", projectId, "scope_sync", null,
                    Map.of("solutionVersionId", versions.get(0).getId(), "scopeCount", created),
                    "立项时按已确认方案带入交付范围 " + created + " 条");
        }
        return created;
    }

    /** 立项前预览：该商机最新确认方案的功能条数（供前端提示「将带入 N 条交付范围」） */
    public int confirmedSolutionItemCount(Long opportunityId) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_solution_item i"
                + " JOIN channel_solution_version v ON v.id=i.solution_version_id AND v.tenant_id=i.tenant_id"
                + " WHERE v.opportunity_id=? AND v.tenant_id=? AND v.deleted=0 AND i.deleted=0 AND v.status='confirmed'"
                + " AND v.version_no=(SELECT MAX(v2.version_no) FROM channel_solution_version v2"
                + "   WHERE v2.opportunity_id=v.opportunity_id AND v2.tenant_id=v.tenant_id AND v2.deleted=0 AND v2.status='confirmed')",
                Long.class, opportunityId, tenant());
        return count == null ? 0 : count.intValue();
    }

    private void snapshotManDayRates(ProjectDO project) {
        project.setManDayFactorSnapshot(manDaySetting("dev.active_day_factor", "1.2", new BigDecimal("9999.99")));
        project.setManDayCostSnapshot(manDaySetting("dev.man_day_cost", "1200", new BigDecimal("9999999999999999.99")));
    }

    private BigDecimal manDaySetting(String key, String defaultValue, BigDecimal limit) {
        String configured = jdbcTemplate.queryForList("SELECT config_value FROM channel_config WHERE config_key=? AND tenant_id=? AND deleted=0",
                String.class, key, tenant()).stream().findFirst().orElse(defaultValue);
        try {
            BigDecimal value = new BigDecimal(configured);
            if (value.signum() < 0 || value.compareTo(limit) > 0 || value.stripTrailingZeros().scale() > 2) {
                throw exception(INVALID_CONFIGURATION);
            }
            return value;
        } catch (NumberFormatException e) {
            throw exception(INVALID_CONFIGURATION);
        }
    }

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
        snapshotManDayRates(project);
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

    /**
     * E-70：看板行内调负责人。
     *
     * <p>只改「谁负责这个项目」这一件事：不动名称、合同、日期，所以给的校验也比整表保存宽容——
     * 已验收 / 已关闭的项目不再换人（换了也没意义，还会让历史归属失真）。
     *
     * @param projectId   项目（商机）编号
     * @param ownerUserId 新负责人
     * @param lockVersion 前端手里的版本号，防止两个人同时改时后写覆盖先写
     * @return 新的版本号
     */
    @Transactional(rollbackFor = Exception.class)
    public Integer changeProjectOwner(Long projectId, Long ownerUserId, Integer lockVersion) {
        businessGuard.requirePermission("channel:project:update");
        ProjectDO current = lockProject(projectId);
        businessGuard.lockOpportunity(current.getOpportunityId());
        if (Set.of("accepted", "closed", "cancelled").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (Objects.equals(current.getOwnerUserId(), ownerUserId)) {
            return current.getLockVersion();
        }
        basicDataGuard.validateOwner(ownerUserId);
        int expected = businessGuard.version(lockVersion, current.getLockVersion());
        if (projectMapper.update(null, new LambdaUpdateWrapper<ProjectDO>().eq(ProjectDO::getId, current.getId())
                .eq(ProjectDO::getLockVersion, expected).set(ProjectDO::getOwnerUserId, ownerUserId)
                .set(ProjectDO::getLockVersion, expected + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        // 商机本身也跟着换负责人：不然「我的项目」里还是老的人
        businessGuard.record(current.getOpportunityId(), "project", current.getId(), "change_owner",
                current.getOwnerUserId(), ownerUserId, "看板行内换负责人");
        return expected + 1;
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeProjectStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:project:change-status");
        // 交付过程状态（planned/delivering/accepting/accepted）由里程碑推算，不再由人直接迁移；
        // 这里只保留「关闭」与「取消」两个人工终态，其余走 applyStatusChange 的完整状态机（Excel 导入用）。
        if (!Set.of("closed", "cancelled").contains(request.getStatus())) {
            throw exception(INVALID_STATE);
        }
        applyStatusChange(request);
    }

    /**
     * 状态机本体：接口与内部流程（Excel 导入）共用。调用方负责权限与事务。
     */
    private void applyStatusChange(ChannelStatusReqVO request) {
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
        if ("accepting".equals(target)) {
            // 有未关闭的 blocker 问题只提醒不拦截，事件里记下来
            Long blockers = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue issue"
                    + " JOIN channel_dev_repository repo ON repo.id=issue.repository_id AND repo.tenant_id=issue.tenant_id"
                    + " WHERE issue.tenant_id=? AND issue.deleted=0 AND repo.deleted=0 AND repo.project_id=?"
                    + " AND issue.severity='blocker' AND issue.status IN ('open','adopted')",
                    Long.class, tenant(), current.getId());
            if (blockers != null && blockers > 0) {
                businessGuard.record(current.getOpportunityId(), "project", current.getId(), "accept_with_blockers", null,
                        Map.of("openBlockers", blockers),
                        "进入验收时还有 " + blockers + " 个未处理的 blocker 问题（不拦截）");
            }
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
        if ("closed".equals(target)) {
            var labor = projectPnlService.labor(current);
            update.setFrozenUsedManDays(labor.usedManDays());
            update.setFrozenInternalLaborCost(labor.internalCost());
        }
        if (projectMapper.update(update, new LambdaUpdateWrapper<ProjectDO>().eq(ProjectDO::getId, current.getId())
                .eq(ProjectDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if (rollbackFromAccepting) {
            // 终验失效时，同步撤回由该验收触发、尚未核销的应收到期日，避免继续产生逾期提醒
            int reset = jdbcTemplate.update("UPDATE channel_receivable_plan plan SET plan.due_date=NULL, plan.lock_version=plan.lock_version+1, plan.updater=?"
                    + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.trigger_type='milestone'"
                    + " AND plan.acceptance_id IN (SELECT acceptance.id FROM (SELECT id FROM channel_acceptance WHERE project_id=? AND tenant_id=?"
                    + " AND deleted=0 AND kind='final' AND status='passed') acceptance)"
                    + " AND NOT EXISTS (SELECT 1 FROM channel_receipt_allocation allocation WHERE allocation.receivable_plan_id=plan.id"
                    + " AND allocation.tenant_id=plan.tenant_id AND allocation.deleted=0 AND allocation.status='active')",
                    actorText(), tenant(), current.getId(), tenant());
            if (reset > 0) {
                businessGuard.record(current.getOpportunityId(), "project", current.getId(), "reset_receivable", null,
                        Map.of("count", reset), "终验失效，撤回验收触发的应收到期日");
            }
            int invalidated = jdbcTemplate.update("UPDATE channel_acceptance SET status='not_started', confirmed_by=NULL,"
                            + " confirmed_contact_id=NULL, completed_time=NULL, updater=?"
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
        ProjectDO project = lockProjectForDelivery(request.getProjectId());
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
        if (savedChange != null && !Objects.equals(savedChange.getProjectId(), project.getId())) {
            throw exception(INVALID_REFERENCE);
        }
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            request.setOurCostDelta(savedChange == null ? null : savedChange.getOurCostDelta());
            request.setSettlementQuoteDelta(savedChange == null ? null : savedChange.getSettlementQuoteDelta());
        }
        if (!businessGuard.hasPermission("channel:finance:presales")) {
            request.setExternalQuoteDelta(savedChange == null ? null : savedChange.getExternalQuoteDelta());
        }
        for (BigDecimal delta : new BigDecimal[]{request.getOurCostDelta(), request.getSettlementQuoteDelta(), request.getExternalQuoteDelta()}) {
            if (delta != null) {
                businessGuard.amount(delta.abs(), false);
            }
        }
        if (request.getEstimatedManDays() != null && (request.getEstimatedManDays().signum() < 0
                || request.getEstimatedManDays().compareTo(new BigDecimal("99999999.99")) > 0
                || request.getEstimatedManDays().stripTrailingZeros().scale() > 2)) {
            throw exception(INVALID_AMOUNT);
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
        ProjectDO project = lockProjectForDelivery(observed.getProjectId());
        ChangeDO current = changeMapper.selectForUpdate(request.getId());
        if (current == null) {
            throw exception(CHANGE_NOT_EXISTS);
        }
        if (Set.of("confirmed","rejected").contains(request.getStatus())) {
            businessGuard.requirePermission("channel:change:settle");
            if (project.getOpportunityId() != null) {
                businessGuard.requireOpportunity(project.getOpportunityId(), true);
            }
        } else {
            businessGuard.requirePermission("channel:change:assess");
        }
        if ("confirmed".equals(request.getStatus()) && "confirmed".equals(current.getStatus())
                && java.util.Objects.equals(request.getSettleMode(), current.getSettleMode())
                && (request.getSettledAmount() == null || current.getSettledAmount() != null
                    && request.getSettledAmount().compareTo(current.getSettledAmount()) == 0)) {
            return;
        }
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
            if (current.getImpactSummary() == null || current.getImpactSummary().isBlank()
                    || current.getEstimatedManDays() == null || current.getScheduleDeltaDays() == null) {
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
            settleChange(project, current, update, request);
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

    private void settleChange(ProjectDO project, ChangeDO current, ChangeDO update, ChannelStatusReqVO request) {
        String mode = request.getSettleMode();
        if (mode == null || !Set.of("contract_adjust", "agreed_price_delta", "free_gift").contains(mode)) {
            throw exception(INVALID_CONFIGURATION);
        }
        BigDecimal amount = "free_gift".equals(mode) ? BigDecimal.ZERO : request.getSettledAmount();
        if (amount == null) {
            throw exception(INVALID_AMOUNT);
        }
        businessGuard.amount(amount.abs(), !"free_gift".equals(mode));
        update.setSettleMode(mode);
        update.setSettledAmount(amount);
        if (Boolean.TRUE.equals(request.getShiftSchedule()) && !Boolean.TRUE.equals(current.getScheduleShifted())) {
            jdbcTemplate.update("UPDATE channel_acceptance SET planned_date=DATE_ADD(planned_date,INTERVAL ? DAY),updater=?"
                            + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND status<>'passed' AND planned_date IS NOT NULL",
                    current.getScheduleDeltaDays(), actorText(), project.getId(), tenant());
            update.setScheduleShifted(true);
        }
        if (current.getEstimatedManDays() != null) {
            jdbcTemplate.update("UPDATE channel_project SET budget_man_days=budget_man_days+?,"
                            + " lock_version=lock_version+1,updater=? WHERE id=? AND tenant_id=? AND deleted=0 AND budget_man_days IS NOT NULL",
                    current.getEstimatedManDays(), actorText(), project.getId(), tenant());
        }
        if ("contract_adjust".equals(mode) && current.getAdjustmentId() == null) {
            if (project.getOwnContractId() == null) {
                throw exception(INVALID_REFERENCE);
            }
            var contract = contractMapper.selectById(project.getOwnContractId());
            // 四期（B-7）：变更结算与合同调整服务统一口径——只认仍有效的 signed 本方合同。
            // 已终止(terminated)合同的金额调整属于「终止调整」独立流程，不能走正常变更结算，
            // 否则合同额会被已冻结的合同再次调整，两端口径不一致。
            if (contract == null || !"own".equals(contract.getKind()) || !"signed".equals(contract.getStatus())
                    || !Objects.equals(contract.getOpportunityId(), project.getOpportunityId())) {
                throw exception(INVALID_STATE);
            }
            String code = "CHG-" + current.getId();
            update.setAdjustmentId(com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_contract_adjustment (contract_id,change_id,code,amount_delta,reason,status,creator,updater,tenant_id)"
                            + " VALUES(?,?,?,?,?,'draft',?,?,?)", contract.getId(), current.getId(), code, amount, current.getTitle(), actorText(), actorText(), tenant()));
        }
        if ("agreed_price_delta".equals(mode) && !Boolean.TRUE.equals(current.getPriceApplied())) {
            businessGuard.requirePermission("channel:finance:secret");
            if (project.getOpportunityId() == null) {
                throw exception(INVALID_REFERENCE);
            }
            var opportunity = opportunityMapper.selectById(project.getOpportunityId());
            // 四期（D-4）：约定价为空时不能当 0 处理——那样「变更后约定价」直接等于变更增量，
            // 欠款和利润全算错。取有效约定价（空则回退到已确认报价的结算价），仍为空就拒绝结算。
            BigDecimal base = effectiveAgreedPrice(opportunity.getId());
            if (base == null) {
                throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                        "这单还没有约定价（也没有已确认的报价），无法按约定价变更结算，请先补约定价");
            }
            BigDecimal next = base.add(amount);
            businessGuard.amount(next, false);
            jdbcTemplate.update("UPDATE channel_opportunity SET agreed_price=?, lock_version=lock_version+1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                    next, actorText(), opportunity.getId(), tenant());
            var evidence = new com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceSaveReqVO();
            evidence.setOpportunityId(opportunity.getId());
            evidence.setPriceType("agreed");
            evidence.setEvidenceType("minutes");
            evidence.setContent(update.getConfirmationEvidence());
            evidence.setRequestKey("project-change-" + current.getId());
            evidence.setAmount(next);
            priceEvidenceService.create(evidence);
            update.setPriceApplied(true);
        }
    }

    // ------------------------------------------------------------------
    // 里程碑（复用 channel_acceptance：kind=milestone 阶段、final 最终验收）
    // ------------------------------------------------------------------

    /**
     * 新建里程碑 / 验收记录。状态一律置未开始，由后端状态机维护；排序不传则取当前最大 +10。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createAcceptance(AcceptanceSaveReqVO request) {
        businessGuard.requirePermission("channel:acceptance:create");
        ProjectDO project = lockProjectForDelivery(request.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())
                || !Set.of("milestone", "final").contains(request.getKind())) {
            throw exception(INVALID_STATE);
        }
        AcceptanceDO acceptance = BeanUtils.toBean(request, AcceptanceDO.class);
        acceptance.setId(null);
        acceptance.setStatus("not_started");
        acceptance.setConfirmedBy(null);
        acceptance.setConfirmedContactId(null);
        acceptance.setCompletedTime(null);
        acceptance.setResult(null);
        if (acceptance.getSortNo() == null) {
            Long max = jdbcTemplate.queryForObject("SELECT COALESCE(MAX(sort_no),0) FROM channel_acceptance"
                    + " WHERE project_id=? AND tenant_id=? AND deleted=0", Long.class, project.getId(), tenant());
            acceptance.setSortNo((max == null ? 0 : max.intValue()) + 10);
        }
        businessGuard.attachments(request.getAttachmentFileIds());
        acceptanceMapper.insert(acceptance);
        businessGuard.record(project.getOpportunityId(), "acceptance", acceptance.getId(), "create", null,
                Map.of("kind", request.getKind()), "创建里程碑");
        return acceptance.getId();
    }

    /** 里程碑改名 / 改计划日期 / 改排序 */
    @Transactional(rollbackFor = Exception.class)
    public void updateMilestone(MilestoneUpdateReqVO request) {
        businessGuard.requirePermission("channel:acceptance:create");
        AcceptanceDO current = requireMilestone(request.getId());
        ProjectDO project = lockProjectForDelivery(current.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getName() == null && request.getPlannedDate() == null && request.getSortNo() == null) {
            return;
        }
        LambdaUpdateWrapper<AcceptanceDO> update = new LambdaUpdateWrapper<AcceptanceDO>().eq(AcceptanceDO::getId, current.getId());
        if (request.getName() != null) {
            update.set(AcceptanceDO::getName, request.getName());
        }
        if (request.getPlannedDate() != null) {
            update.set(AcceptanceDO::getPlannedDate, request.getPlannedDate());
        }
        if (request.getSortNo() != null) {
            update.set(AcceptanceDO::getSortNo, request.getSortNo());
        }
        acceptanceMapper.update(null, update);
        businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "update", null,
                Map.of("name", Objects.toString(request.getName(), ""), "plannedDate", Objects.toString(request.getPlannedDate(), "")),
                "修改里程碑");
    }

    /** 拖动排序：按 ids 数组顺序写 sort_no = (index+1)*10 */
    @Transactional(rollbackFor = Exception.class)
    public void reorderMilestones(MilestoneReorderReqVO request) {
        businessGuard.requirePermission("channel:acceptance:create");
        ProjectDO project = lockProjectForDelivery(request.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        List<AcceptanceDO> milestones = acceptanceMapper.selectListByProject(project.getId());
        Set<Long> owned = new HashSet<>();
        for (AcceptanceDO milestone : milestones) {
            owned.add(milestone.getId());
        }
        Set<Long> seen = new HashSet<>();
        for (Long id : request.getIds()) {
            if (id == null || !owned.contains(id) || !seen.add(id)) {
                throw exception(INVALID_REFERENCE);
            }
        }
        for (int index = 0; index < request.getIds().size(); index++) {
            acceptanceMapper.update(null, new LambdaUpdateWrapper<AcceptanceDO>()
                    .eq(AcceptanceDO::getId, request.getIds().get(index))
                    .set(AcceptanceDO::getSortNo, (index + 1) * 10));
        }
        businessGuard.record(project.getOpportunityId(), "acceptance", project.getId(), "reorder", null,
                Map.of("ids", request.getIds()), "调整里程碑顺序");
    }

    /** 开始里程碑：未开始 / 已退回 → 进行中 */
    @Transactional(rollbackFor = Exception.class)
    public void startMilestone(Long id) {
        businessGuard.requirePermission("channel:acceptance:create");
        AcceptanceDO observed = requireMilestone(id);
        ProjectDO project = lockProjectForDelivery(observed.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        AcceptanceDO current = acceptanceMapper.selectForUpdate(id);
        if (!Set.of("not_started", "failed").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        acceptanceMapper.update(null, new LambdaUpdateWrapper<AcceptanceDO>()
                .eq(AcceptanceDO::getId, current.getId()).eq(AcceptanceDO::getStatus, current.getStatus())
                .set(AcceptanceDO::getStatus, "in_progress"));
        businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "start",
                Map.of("status", current.getStatus()), Map.of("status", "in_progress"), "开始里程碑");
        recomputeProjectStatus(project.getId());
    }

    /** 完成里程碑：未开始 / 进行中 → 已完成，并触发挂在本里程碑上的应收 */
    @Transactional(rollbackFor = Exception.class)
    public void completeMilestone(MilestoneCompleteReqVO request) {
        businessGuard.requirePermission("channel:acceptance:confirm");
        AcceptanceDO observed = requireMilestone(request.getId());
        ProjectDO project = lockProjectForDelivery(observed.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        AcceptanceDO current = acceptanceMapper.selectForUpdate(request.getId());
        if (!Set.of("not_started", "in_progress").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        businessGuard.contact(request.getConfirmedContactId(), project.getOpportunityId());
        businessGuard.attachments(request.getAttachmentFileIds(), current.getAttachmentFileIds());
        LocalDate completedDate = request.getCompletedDate() == null ? LocalDate.now() : request.getCompletedDate();
        // 四期（B-6）：完成日期不能晚于今天——否则应受到期日会被顺带推到未来，逾期提醒也跟着消失
        if (completedDate.isAfter(LocalDate.now())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "完成日期不能晚于今天");
        }
        LocalDateTime completedTime = request.getCompletedDate() == null
                ? LocalDateTime.now() : completedDate.atStartOfDay();
        AcceptanceDO update = new AcceptanceDO();
        update.setStatus("passed");
        update.setResult(request.getResult());
        update.setConfirmedBy(businessGuard.actor());
        update.setConfirmedContactId(request.getConfirmedContactId());
        update.setCompletedTime(completedTime);
        update.setAttachmentFileIds(request.getAttachmentFileIds());
        if (acceptanceMapper.update(update, new LambdaUpdateWrapper<AcceptanceDO>().eq(AcceptanceDO::getId, current.getId())
                .eq(AcceptanceDO::getStatus, current.getStatus())) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        // 触发挂在这个里程碑上、尚未核销的应收：到期日 = 指定日期，否则 = 完成日 + 账期天数（任意里程碑都生效）
        int triggered = jdbcTemplate.update("UPDATE channel_receivable_plan SET due_date=COALESCE(?, DATE_ADD(?, INTERVAL COALESCE(payment_term_days,0) DAY)),"
                + "lock_version=lock_version+1,updater=?"
                + " WHERE acceptance_id=? AND tenant_id=? AND deleted=0 AND status='active' AND due_date IS NULL AND plan_kind<>'warranty'",
                request.getPaymentDueDate(), completedDate, actorText(), current.getId(), tenant());
        if ("final".equals(current.getKind()) && project.getOwnContractId() != null) {
            triggered += jdbcTemplate.update("UPDATE channel_receivable_plan"
                            + " SET due_date=DATE_ADD(?,INTERVAL COALESCE(warranty_days,365) DAY),lock_version=lock_version+1,updater=?"
                            + " WHERE contract_id=? AND tenant_id=? AND deleted=0 AND status='active' AND plan_kind='warranty' AND due_date IS NULL",
                    completedDate, actorText(), project.getOwnContractId(), tenant());
        }
        if (triggered > 0) {
            businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "trigger_receivable", null,
                    Map.of("count", triggered), "里程碑完成触发应收计划到期日");
        }
        businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "complete",
                Map.of("status", current.getStatus()), Map.of("status", "passed", "result", Objects.toString(request.getResult(), "")), "完成里程碑");
        recomputeProjectStatus(project.getId());
    }

    /**
     * 退回里程碑：已完成 → 进行中（清空完成信息）；进行中 / 老 failed → 保持进行中，只记原因。
     * 同时撤回挂在本里程碑上、尚未核销的应收到期日。
     */
    @Transactional(rollbackFor = Exception.class)
    public void reopenMilestone(MilestoneReopenReqVO request) {
        businessGuard.requirePermission("channel:acceptance:confirm");
        AcceptanceDO observed = requireMilestone(request.getId());
        ProjectDO project = lockProjectForDelivery(observed.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        AcceptanceDO current = acceptanceMapper.selectForUpdate(request.getId());
        if (!Set.of("passed", "in_progress", "failed").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        boolean wasPassed = "passed".equals(current.getStatus());
        LambdaUpdateWrapper<AcceptanceDO> update = new LambdaUpdateWrapper<AcceptanceDO>()
                .eq(AcceptanceDO::getId, current.getId()).eq(AcceptanceDO::getStatus, current.getStatus())
                .set(AcceptanceDO::getStatus, "in_progress").set(AcceptanceDO::getResult, request.getReason());
        if (wasPassed) {
            update.set(AcceptanceDO::getCompletedTime, null)
                    .set(AcceptanceDO::getConfirmedBy, null)
                    .set(AcceptanceDO::getConfirmedContactId, null);
        }
        if (acceptanceMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        // 四期（D-11）：退回时要撤回由它触发、尚未核销的应收到期日，避免继续产生逾期提醒。
        //   原来有两个口子：
        //   ① 只排除了「已核销」，没排除「已批准平账扣减」——有扣减的期次也被清到期日，账就对不上；
        //   ② 终验时质保期次按 contract_id 设到期日，退回只按 acceptance_id 撤回，质保期次永远漏掉。
        //   「未核销」判断统一按「没有有效分摊」来算。
        int reset = jdbcTemplate.update("UPDATE channel_receivable_plan plan SET plan.due_date=NULL, plan.lock_version=plan.lock_version+1, plan.updater=?"
                + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.acceptance_id=?"
                + " AND NOT EXISTS (SELECT 1 FROM channel_receipt_allocation allocation WHERE allocation.receivable_plan_id=plan.id"
                + " AND allocation.tenant_id=plan.tenant_id AND allocation.deleted=0 AND allocation.status='active')"
                + " AND NOT EXISTS (SELECT 1 FROM channel_receivable_deduction d WHERE d.receivable_plan_id=plan.id"
                + " AND d.tenant_id=plan.tenant_id AND d.deleted=0 AND d.status='approved')",
                actorText(), tenant(), current.getId());
        // 终验退回：同时撤回质保期次的到期日（终验完成时按合同批量设的）
        if ("final".equals(current.getKind()) && project.getOwnContractId() != null) {
            reset += jdbcTemplate.update("UPDATE channel_receivable_plan plan SET plan.due_date=NULL,"
                            + " plan.lock_version=plan.lock_version+1, plan.updater=?"
                            + " WHERE plan.contract_id=? AND plan.tenant_id=? AND plan.deleted=0"
                            + " AND plan.status='active' AND plan.plan_kind='warranty'"
                            + " AND NOT EXISTS (SELECT 1 FROM channel_receipt_allocation allocation"
                            + "   WHERE allocation.receivable_plan_id=plan.id AND allocation.tenant_id=plan.tenant_id"
                            + "   AND allocation.deleted=0 AND allocation.status='active')"
                            + " AND NOT EXISTS (SELECT 1 FROM channel_receivable_deduction d"
                            + "   WHERE d.receivable_plan_id=plan.id AND d.tenant_id=plan.tenant_id"
                            + "   AND d.deleted=0 AND d.status='approved')",
                    actorText(), project.getOwnContractId(), tenant());
        }
        if (reset > 0) {
            businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "reset_receivable", null,
                    Map.of("count", reset), "里程碑退回，撤回触发的应收到期日");
        }
        businessGuard.record(project.getOpportunityId(), "acceptance", current.getId(), "reopen",
                Map.of("status", current.getStatus()), Map.of("status", "in_progress", "reason", Objects.toString(request.getReason(), "")), "退回里程碑");
        recomputeProjectStatus(project.getId());
    }

    /** 删除里程碑：挂着有效应收时拒绝；否则软删并推算项目状态 */
    @Transactional(rollbackFor = Exception.class)
    public void deleteMilestone(Long id) {
        businessGuard.requirePermission("channel:acceptance:create");
        AcceptanceDO observed = requireMilestone(id);
        ProjectDO project = lockProjectForDelivery(observed.getProjectId());
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        Long attached = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_receivable_plan"
                + " WHERE acceptance_id=? AND tenant_id=? AND deleted=0 AND status='active'", Long.class, id, tenant());
        if (attached != null && attached > 0) {
            throw exception(INVALID_STATE);
        }
        acceptanceMapper.deleteById(id);
        businessGuard.record(project.getOpportunityId(), "acceptance", id, "delete", Map.of("status", observed.getStatus()),
                null, "删除里程碑");
        recomputeProjectStatus(project.getId());
    }

    /** 按本方合同签约日排计划日期：planned_date 为空且 offset_days 不为空的里程碑 = 签约日 + offset_days */
    @Transactional(rollbackFor = Exception.class)
    public void scheduleMilestones(Long projectId) {
        businessGuard.requirePermission("channel:acceptance:create");
        ProjectDO project = lockProjectForDelivery(projectId);
        if (Set.of("closed", "cancelled").contains(project.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (project.getOwnContractId() == null) {
            throw exception(INVALID_STATE);
        }
        var contract = contractMapper.selectById(project.getOwnContractId());
        if (contract == null || contract.getSignedDate() == null) {
            throw exception(INVALID_STATE);
        }
        int updated = jdbcTemplate.update("UPDATE channel_acceptance SET planned_date=DATE_ADD(?, INTERVAL offset_days DAY)"
                + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND planned_date IS NULL AND offset_days IS NOT NULL",
                contract.getSignedDate(), project.getId(), tenant());
        businessGuard.record(project.getOpportunityId(), "acceptance", project.getId(), "schedule", null,
                Map.of("count", updated, "signedDate", contract.getSignedDate().toString()), "按签约日排里程碑计划日期");
    }

    /** 兼容旧接口 POST /confirm：passed 走完成、failed 走退回 */
    @Transactional(rollbackFor = Exception.class)
    public void recordAcceptanceResult(AcceptanceResultReqVO request) {
        businessGuard.requirePermission("channel:acceptance:confirm");
        if ("passed".equals(request.getStatus())) {
            MilestoneCompleteReqVO complete = new MilestoneCompleteReqVO();
            complete.setId(request.getId());
            complete.setResult(request.getResult());
            complete.setConfirmedContactId(request.getConfirmedContactId());
            complete.setAttachmentFileIds(request.getAttachmentFileIds());
            complete.setPaymentDueDate(request.getPaymentDueDate());
            completeMilestone(complete);
            return;
        }
        if ("failed".equals(request.getStatus())) {
            MilestoneReopenReqVO reopen = new MilestoneReopenReqVO();
            reopen.setId(request.getId());
            reopen.setReason(request.getResult());
            reopenMilestone(reopen);
            return;
        }
        throw exception(INVALID_STATE);
    }

    private AcceptanceDO requireMilestone(Long id) {
        AcceptanceDO acceptance = id == null ? null : acceptanceMapper.selectById(id);
        if (acceptance == null) {
            throw exception(ACCEPTANCE_NOT_EXISTS);
        }
        return acceptance;
    }

    /**
     * 由里程碑推算项目状态；closed/cancelled 不动；项目没有里程碑时不动。
     *
     * <p>规则（按 sort_no 升序）：
     * <ul>
     *   <li>全部未开始 → planned</li>
     *   <li>有开始，但终验（kind=final，取最后一个）还没开始 → delivering</li>
     *   <li>终验进行中 / 已退回 → accepting</li>
     *   <li>终验已完成 → accepted</li>
     * </ul>
     */
    @Transactional(rollbackFor = Exception.class)
    public void recomputeProjectStatus(Long projectId) {
        ProjectDO project = projectMapper.selectById(projectId);
        if (project == null || Set.of("closed", "cancelled").contains(project.getStatus())) {
            return;
        }
        List<AcceptanceDO> milestones = acceptanceMapper.selectListByProject(projectId);
        if (milestones.isEmpty()) {
            return;
        }
        AcceptanceDO finalMilestone = null;
        for (AcceptanceDO milestone : milestones) {
            if ("final".equals(milestone.getKind())) {
                finalMilestone = milestone;
            }
        }
        if (finalMilestone == null) {
            finalMilestone = milestones.get(milestones.size() - 1);
        }
        boolean anyStarted = milestones.stream().anyMatch(m -> !"not_started".equals(m.getStatus()));
        boolean finalStarted = !"not_started".equals(finalMilestone.getStatus());
        String target;
        if (!anyStarted) {
            target = "planned";
        } else if (!finalStarted) {
            target = "delivering";
        } else if ("passed".equals(finalMilestone.getStatus())) {
            target = "accepted";
        } else {
            target = "accepting";
        }
        if (target.equals(project.getStatus())) {
            return;
        }
        int expected = project.getLockVersion() == null ? 0 : project.getLockVersion();
        LambdaUpdateWrapper<ProjectDO> update = new LambdaUpdateWrapper<ProjectDO>()
                .eq(ProjectDO::getId, project.getId()).eq(ProjectDO::getLockVersion, expected)
                .set(ProjectDO::getStatus, target).set(ProjectDO::getLockVersion, expected + 1);
        if ("planned".equals(project.getStatus()) && !"planned".equals(target) && project.getActualStartDate() == null) {
            update.set(ProjectDO::getActualStartDate, LocalDate.now());
        }
        if ("accepted".equals(target) && project.getActualEndDate() == null) {
            update.set(ProjectDO::getActualEndDate, LocalDate.now());
        }
        if (projectMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        log.info("[recomputeProjectStatus][项目({}) 由里程碑推算状态 {} -> {}]", project.getId(), project.getStatus(), target);
        businessGuard.record(project.getOpportunityId(), "project", project.getId(), "recompute_status",
                Map.of("status", project.getStatus()), Map.of("status", target), "按里程碑推算项目状态");
    }

    private ProjectDO lockProjectForDelivery(Long id) {
        return lockProject(id, true);
    }

    private ProjectDO lockProject(Long id) {
        return lockProject(id, false);
    }

    private ProjectDO lockProject(Long id, boolean delivery) {
        ProjectDO observed = id == null ? null : projectMapper.selectById(id);
        if (observed == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (delivery) {
            businessGuard.lockProjectForDelivery(id);
        } else if (observed.getOpportunityId() != null) {
            businessGuard.lockOpportunity(observed.getOpportunityId());
        }
        if (!delivery && observed.getOwnContractId() != null) {
            contractMapper.selectForUpdate(observed.getOwnContractId());
        }
        ProjectDO current = projectMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return current;
    }

    // ------------------------------------------------------------------
    // 研发闭环第一期：商机转项目、Excel 自动建项目、内部项目
    // ------------------------------------------------------------------

    /** 一次导入里项目同步的结果 */
    public record ProjectSyncResult(Long projectId, boolean created, boolean changed, String statusFrom, String statusTo) {
    }

    /** 项目状态推进顺序（只往前推） */
    private static final List<String> PROJECT_STATUS_ORDER = List.of("planned", "delivering", "accepting", "accepted");

    /** 商机转项目：幂等，已有项目直接返回；用默认模板生成里程碑；写一条 opportunity_converted_to_project 事件 */
    @Transactional(rollbackFor = Exception.class)
    public Long convertOpportunity(Long opportunityId) {
        return convertOpportunity(opportunityId, null);
    }

    /** 商机转项目：指定里程碑模板（templateId 为空用默认模板） */
    @Transactional(rollbackFor = Exception.class)
    public Long convertOpportunity(Long opportunityId, Long templateId) {
        businessGuard.requirePermission("channel:project:create");
        ProjectDO existing = findProject(opportunityId);
        if (existing != null) {
            return existing.getId();
        }
        businessGuard.lockOpportunity(opportunityId);
        existing = findProject(opportunityId);
        if (existing != null) {
            return existing.getId();
        }
        Map<String, Object> opportunity = jdbcTemplate.queryForMap("SELECT name, owner_user_id, stage FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", opportunityId, tenant());
        // 已有已签/已终止的本方合同时必须挂上，否则项目 own_contract_id 为空，
        // 应收台账 / 损益 / 交付验收按 own_contract_id 的 JOIN 全部查不到这个项目。
        Long ownContractId = jdbcTemplate.queryForList("SELECT id FROM channel_contract WHERE opportunity_id=? AND tenant_id=?"
                        + " AND deleted=0 AND kind='own' AND status IN ('signed','terminated')"
                        + " ORDER BY signed_date DESC, id DESC LIMIT 1", Long.class, opportunityId, tenant())
                .stream().findFirst().orElse(null);
        ProjectDO project = insertProject(opportunityId, (String) opportunity.get("name"),
                ((Number) opportunity.get("owner_user_id")).longValue(), ownContractId, false, "convert");
        int milestoneCount = generateMilestones(project.getId(), templateId);
        businessGuard.record(opportunityId, "opportunity", opportunityId, "opportunity_converted_to_project",
                null, Map.of("projectId", project.getId(), "milestoneCount", milestoneCount), "商机转为交付项目");
        // 重扫仓库做规则推荐耗时较长，放到事务提交后异步执行，转项目接口立即返回
        scheduleResuggestAfterCommit();
        log.info("[convertOpportunity][商机({}) 转为项目({})，生成 {} 个里程碑]", opportunityId, project.getId(), milestoneCount);
        return project.getId();
    }

    /** 内部项目（如本平台自身）：没有商机、合同与回款，只用于绑仓库和 AI Review */
    @Transactional(rollbackFor = Exception.class)
    public Long createInternalProject(String name, Long ownerUserId) {
        businessGuard.requirePermission("channel:project:create");
        basicDataGuard.validateOwner(ownerUserId);
        ProjectDO project = insertProject(null, name, ownerUserId, null, false, "manual");
        businessGuard.record(null, "project", project.getId(), "create_internal", null,
                Map.of("name", project.getName()), "新建内部项目");
        return project.getId();
    }

    /**
     * Excel 导入：公司签约且有已签本方合同 → 建/更新项目，并按「公司进展」推进状态。
     * 状态推进走同一套状态机；走不动（例如还没通过终验就标已完成）就停在当前状态，由人处理。
     */
    @Transactional(rollbackFor = Exception.class)
    public ProjectSyncResult syncProjectFromImport(Long opportunityId, Long ownContractId, String projectName,
                                                   Long ownerUserId, boolean needDev, String devStatusText) {
        ProjectDO project = findProject(opportunityId);
        boolean created = false;
        if (project == null) {
            project = insertProject(opportunityId, projectName, ownerUserId, ownContractId, needDev, "excel");
            created = true;
        }
        // 项目还没有里程碑时按默认模板生成，并按导入推到的状态补标（补标不写 completed_time，避免一导入就算出到期日、触发超期提醒）
        boolean generatedMilestones = false;
        if (acceptanceMapper.selectListByProject(project.getId()).isEmpty()) {
            generateMilestones(project.getId(), null);
            generatedMilestones = true;
        }
        String from = project.getStatus();
        // 定开一旦标记就保持；本方合同只补空，不覆盖
        boolean merged = needDev || Boolean.TRUE.equals(project.getNeedDev());
        boolean changed = created || merged != Boolean.TRUE.equals(project.getNeedDev())
                || !Objects.equals(StrUtil.blankToDefault(devStatusText, ""), StrUtil.blankToDefault(project.getDevStatusText(), ""))
                || (ownContractId != null && project.getOwnContractId() == null);
        if (changed) {
            jdbcTemplate.update("UPDATE channel_project SET need_dev=?, dev_status_text=?, own_contract_id=COALESCE(own_contract_id,?),"
                            + " lock_version=lock_version+1, updater=? WHERE tenant_id=? AND id=?",
                    merged, StrUtil.maxLength(devStatusText, 100), ownContractId, actorText(), tenant(), project.getId());
        }
        String target = mapDevStatus(devStatusText);
        if (generatedMilestones && target != null) {
            backfillMilestonesFromImport(project.getId(), target);
        }
        String to = target == null ? from : advanceProjectStatus(project.getId(), target, "Excel 导入按「公司进展」推进");
        return new ProjectSyncResult(project.getId(), created, changed || !Objects.equals(from, to), from, to);
    }

    /**
     * Excel 导入按目标状态补标里程碑：
     * <ul>
     *   <li>accepted：全部已完成；</li>
     *   <li>accepting：终验进行中、其余已完成；</li>
     *   <li>delivering：只把第一个里程碑（sort_no 最小）标为进行中，其余保持未开始；</li>
     *   <li>planned 或对不上的进展：不动。</li>
     * </ul>
     * 补标不写 completed_time（避免一导入就算出到期日、触发超期提醒），但凡是标成 passed 的都要写确认人
     * （约束要求已完成必须有确认人），result 为空时补一句来源，交付页能看出是导入补标的。
     */
    private void backfillMilestonesFromImport(Long projectId, String target) {
        Long actor = businessGuard.actor();
        String updater = actor.toString();
        switch (target) {
            case "accepted" -> jdbcTemplate.update("UPDATE channel_acceptance SET status='passed', confirmed_by=?,"
                    + " result=COALESCE(NULLIF(result,''),'Excel 导入补标'), updater=?"
                    + " WHERE project_id=? AND tenant_id=? AND deleted=0",
                    actor, updater, projectId, tenant());
            case "accepting" -> {
                jdbcTemplate.update("UPDATE channel_acceptance SET status='passed', confirmed_by=?,"
                        + " result=COALESCE(NULLIF(result,''),'Excel 导入补标'), updater=?"
                        + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND kind<>'final'",
                        actor, updater, projectId, tenant());
                jdbcTemplate.update("UPDATE channel_acceptance SET status='in_progress', updater=?"
                        + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND kind='final'",
                        updater, projectId, tenant());
            }
            case "delivering" -> {
                // 「开发中」只代表开始动工：只把第一个里程碑标为进行中，其余保持未开始，避免交付进度被补标过头
                List<AcceptanceDO> milestones = acceptanceMapper.selectListByProject(projectId);
                if (!milestones.isEmpty()) {
                    jdbcTemplate.update("UPDATE channel_acceptance SET status='in_progress', updater=?"
                                    + " WHERE id=? AND tenant_id=? AND deleted=0 AND status='not_started'",
                            updater, milestones.get(0).getId(), tenant());
                }
            }
            default -> {
                // planned 或对不上的进展：保持未开始
            }
        }
    }

    /**
     * 一次性维护：给当前租户下还没有任何里程碑的项目套默认模板，并按项目当前状态补标。
     *
     * <p>只处理「一条里程碑都没有」的项目，因此可重复执行（幂等）；已有里程碑的项目直接跳过。
     * 补标按导入状态优先，<b>不</b>调用 {@link #recomputeProjectStatus(Long)}，避免把导入来的状态推算回去。
     * closed / cancelled 只生成里程碑、不补标。返回本次处理（生成里程碑）的项目数。
     */
    @Transactional(rollbackFor = Exception.class)
    public int backfillMilestonesForAllProjects() {
        businessGuard.requirePermission("channel:acceptance:create");
        List<Map<String, Object>> projects = jdbcTemplate.queryForList(
                "SELECT project.id, project.status FROM channel_project project"
                        + " WHERE project.tenant_id=? AND project.deleted=0"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_acceptance acceptance"
                        + "   WHERE acceptance.project_id=project.id AND acceptance.tenant_id=project.tenant_id"
                        + "   AND acceptance.deleted=0)",
                tenant());
        int processed = 0;
        for (Map<String, Object> row : projects) {
            Long projectId = ((Number) row.get("id")).longValue();
            String status = String.valueOf(row.get("status"));
            generateMilestones(projectId, null);
            if (Set.of("planned", "delivering", "accepting", "accepted").contains(status)) {
                backfillMilestonesFromImport(projectId, status);
            }
            processed++;
        }
        log.info("[backfillMilestonesForAllProjects][租户({}) 为 {} 个无里程碑项目补生成里程碑]", tenant(), processed);
        return processed;
    }

    /** 供内部流程推进项目状态：不校验接口权限，仍走同一套状态机、事件与副作用；只往前推，走不动就停 */
    @Transactional(rollbackFor = Exception.class)
    public String advanceProjectStatus(Long projectId, String target, String reason) {
        ProjectDO current = lockProject(projectId);
        int targetIndex = PROJECT_STATUS_ORDER.indexOf(target);
        int currentIndex = PROJECT_STATUS_ORDER.indexOf(current.getStatus());
        if (targetIndex < 0 || currentIndex < 0 || currentIndex >= targetIndex) {
            return current.getStatus();
        }
        for (int index = currentIndex + 1; index <= targetIndex; index++) {
            ChannelStatusReqVO step = new ChannelStatusReqVO();
            step.setId(projectId);
            step.setStatus(PROJECT_STATUS_ORDER.get(index));
            step.setReason(reason);
            step.setLockVersion(projectMapper.selectById(projectId).getLockVersion());
            try {
                applyStatusChange(step);
            } catch (ServiceException error) {
                // 例如还没通过终验：停在上一状态
                log.info("[advanceProjectStatus][项目({}) 推进到 {} 失败：{}]", projectId, step.getStatus(), error.getMessage());
                break;
            }
        }
        return projectMapper.selectById(projectId).getStatus();
    }

    /**
     * 原表标记已完成/已上线，但系统里没有通过的终验时，按导入记录补一条终验并推到已验收。
     * 由导入确认页的「补验收」调用（注明来源是 Excel）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long acceptProjectFromImport(Long projectId, String evidence) {
        businessGuard.requirePermission("channel:acceptance:create");
        ProjectDO current = lockProject(projectId);
        if (!Set.of("planned", "delivering", "accepting").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        advanceProjectStatus(projectId, "accepting", "Excel 导入补验收");
        AcceptanceSaveReqVO request = new AcceptanceSaveReqVO();
        request.setProjectId(projectId);
        request.setKind("final");
        request.setName("Excel 导入补验收");
        Long acceptanceId = createAcceptance(request);
        AcceptanceResultReqVO result = new AcceptanceResultReqVO();
        result.setId(acceptanceId);
        result.setStatus("passed");
        result.setResult(StrUtil.maxLength(StrUtil.blankToDefault(evidence, "原表标记已完成/已上线，按 Excel 记录补验收"), 500));
        businessGuard.requirePermission("channel:acceptance:confirm");
        recordAcceptanceResult(result);
        String status = advanceProjectStatus(projectId, "accepted", "Excel 导入补验收后推进");
        log.info("[acceptProjectFromImport][项目({}) 补验收后状态 {}]", projectId, status);
        return acceptanceId;
    }

    /** 「公司进展」→ 项目状态；对不上的返回 null（只更新原文，不改状态） */
    public static String mapDevStatus(String text) {
        String value = StrUtil.trimToEmpty(text);
        if (value.isEmpty()) {
            return null;
        }
        if (value.contains("已完成") || value.contains("已验收") || value.contains("已上线")) {
            return "accepted";
        }
        if (value.contains("开发中") || value.contains("实施中") || value.contains("测试中")) {
            return "delivering";
        }
        if (value.contains("未开始") || value.contains("待开发")) {
            return "planned";
        }
        return null;
    }

    private ProjectDO findProject(Long opportunityId) {
        if (opportunityId == null) {
            return null;
        }
        List<ProjectDO> list = projectMapper.selectList(new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getOpportunityId, opportunityId).orderByAsc(ProjectDO::getId).last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private ProjectDO insertProject(Long opportunityId, String name, Long ownerUserId, Long ownContractId,
                                    boolean needDev, String source) {
        ProjectDO project = new ProjectDO();
        project.setOpportunityId(opportunityId);
        project.setOwnContractId(ownContractId);
        project.setBaselineSolutionVersionId(null);
        project.setCode(nextProjectCode(opportunityId));
        project.setName(StrUtil.sub(StrUtil.blankToDefault(name, "未命名项目"), 0, 200));
        project.setOwnerUserId(ownerUserId);
        project.setStatus("planned");
        project.setNeedDev(needDev);
        project.setInternal(opportunityId == null);
        project.setSource(source);
        project.setLockVersion(0);
        snapshotManDayRates(project);
        projectMapper.insert(project);
        return project;
    }

    /** 没有模板时的内置兜底：只有一步终验 */
    private static final String FALLBACK_MILESTONE_STEPS = "[{\"name\":\"终验\",\"days\":null}]";

    /**
     * 按模板给项目生成里程碑（全部未开始），返回生成条数。
     *
     * <p>模板取 templateId 指定 → 默认模板（is_default=1）→ 内置兜底；steps 为 JSON 数组，
     * 每步取 name、days（可空）。最后一步 kind=final，其余 milestone；sort_no=(index+1)*10；
     * offset_days 为从第一步到当前步 days 的累计和，一旦某步 days 为空，从该步起 offset_days 都留空。
     */
    /** 按派单即将使用的模板，找出第一个没写天数的步骤序号（从 1 开始）；没断档返回 0 */
    private int firstStepWithoutDays(Long templateId) {
        String stepsJson = null;
        if (templateId != null) {
            List<String> byId = jdbcTemplate.queryForList("SELECT steps FROM channel_milestone_template"
                    + " WHERE id=? AND tenant_id=? AND deleted=0", String.class, templateId, tenant());
            stepsJson = byId.isEmpty() ? null : byId.get(0);
        }
        if (stepsJson == null) {
            List<String> byDefault = jdbcTemplate.queryForList("SELECT steps FROM channel_milestone_template"
                    + " WHERE tenant_id=? AND deleted=0 AND is_default=b'1' ORDER BY id LIMIT 1", String.class, tenant());
            stepsJson = byDefault.isEmpty() ? null : byDefault.get(0);
        }
        if (stepsJson == null || stepsJson.isBlank()) {
            return 0;
        }
        JSONArray steps = JSONUtil.parseArray(stepsJson);
        // 最后一步是终验：天数本来就留空（默认模板就如此），闸门没意义，只看中间有没有断档
        for (int index = 0; index < steps.size() - 1; index++) {
            Integer days = steps.getJSONObject(index).getInt("days");
            if (days == null) {
                return index + 1;
            }
        }
        return 0;
    }

    private int generateMilestones(Long projectId, Long templateId) {
        String stepsJson = null;
        if (templateId != null) {
            List<String> byId = jdbcTemplate.queryForList("SELECT steps FROM channel_milestone_template"
                    + " WHERE id=? AND tenant_id=? AND deleted=0", String.class, templateId, tenant());
            stepsJson = byId.isEmpty() ? null : byId.get(0);
        }
        if (stepsJson == null) {
            List<String> byDefault = jdbcTemplate.queryForList("SELECT steps FROM channel_milestone_template"
                    + " WHERE tenant_id=? AND deleted=0 AND is_default=b'1' ORDER BY id LIMIT 1", String.class, tenant());
            stepsJson = byDefault.isEmpty() ? null : byDefault.get(0);
        }
        if (stepsJson == null) {
            // 没有默认模板（比如默认模板被删了）：退而取任意一套，别退回只有终验的内置兜底
            List<String> any = jdbcTemplate.queryForList("SELECT steps FROM channel_milestone_template"
                    + " WHERE tenant_id=? AND deleted=0 ORDER BY id LIMIT 1", String.class, tenant());
            stepsJson = any.isEmpty() ? null : any.get(0);
        }
        if (stepsJson == null || stepsJson.isBlank()) {
            stepsJson = FALLBACK_MILESTONE_STEPS;
        }
        return generateMilestones(projectId, stepsJson, null);
    }

    private int generateMilestones(Long projectId, String stepsJson, LocalDate baseDate) {
        JSONArray steps = JSONUtil.parseArray(stepsJson);
        int count = steps.size();
        int cumulative = 0;
        boolean broken = false;
        for (int index = 0; index < count; index++) {
            JSONObject step = steps.getJSONObject(index);
            String name = StrUtil.sub(StrUtil.blankToDefault(step.getStr("name"), "里程碑" + (index + 1)), 0, 200);
            Integer days = step.getInt("days");
            if (days == null) {
                broken = true;
            } else if (!broken) {
                cumulative += days;
            }
            AcceptanceDO milestone = new AcceptanceDO();
            milestone.setProjectId(projectId);
            milestone.setName(name);
            milestone.setKind(index == count - 1 ? "final" : "milestone");
            milestone.setStatus("not_started");
            milestone.setSortNo((index + 1) * 10);
            milestone.setOffsetDays(broken ? null : cumulative);
            milestone.setPlannedDate(baseDate == null || broken ? null : baseDate.plusDays(cumulative));
            acceptanceMapper.insert(milestone);
        }
        return count;
    }

    /** 项目编码：按商机生成，重复（含已删除的）就往后加序号 */
    private String nextProjectCode(Long opportunityId) {
        String base = opportunityId == null ? "INT" : "OPP" + opportunityId;
        for (int suffix = 1; suffix <= 50; suffix++) {
            String code = suffix == 1 ? base : base + "-" + suffix;
            Long exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_project WHERE tenant_id=? AND code=?",
                    Long.class, tenant(), code);
            if (exists == null || exists == 0) {
                return code;
            }
        }
        throw exception(INVALID_CONFIGURATION);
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

    /** 新建项目后，让待匹配的仓库重新跑一遍规则推荐；失败不影响主流程 */
    public void resuggestDevRepositories() {
        try {
            devMatchService.resuggestPendingRuleOnly();
        } catch (RuntimeException error) {
            log.warn("[resuggestDevRepositories][重推仓库推荐失败：{}]", error.getMessage());
        }
    }

    /**
     * 转项目后重推仓库推荐：事务提交后在后台异步执行，接口立即返回；失败只记日志，绝不影响转项目。
     *
     * <p>重扫 200 个仓库做规则推荐耗时较长，若在同一事务里同步跑会长时间锁住商机、接口超时。
     */
    private void scheduleResuggestAfterCommit() {
        Long tenantId = tenant();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submitResuggest(tenantId);
                }
            });
            return;
        }
        // 没有活动事务（例如已被上层事务托管）时直接提交，避免任务被漏掉
        submitResuggest(tenantId);
    }

    /**
     * 提交到后台线程池：异步线程里重新设置租户再跑、跑完清理（try/finally）。
     * 线程池队列有界，拒绝时只记日志，不影响转项目。
     */
    private void submitResuggest(Long tenantId) {
        try {
            RESUGGEST_EXECUTOR.execute(() -> {
                TenantContextHolder.setTenantId(tenantId);
                try {
                    resuggestDevRepositories();
                } catch (RuntimeException error) {
                    log.warn("[resuggestDevRepositories][异步重推仓库推荐失败：{}]", error.getMessage());
                } finally {
                    TenantContextHolder.clear();
                }
            });
        } catch (RejectedExecutionException error) {
            log.warn("[resuggestDevRepositories][重推仓库推荐任务被拒绝，跳过本次：{}]", error.getMessage());
        }
    }

    private Long tenant() { return ChannelTenantContext.tenantId(); }
    /**
     * 有效约定价：优先商机上填的，其次最近一版已确认报价的渠道结算价。
     *
     * <p>口径与 {@code ChannelAmountSql.AGREED_PRICE} 一致，只是这里要 Java 值。
     */
    private BigDecimal effectiveAgreedPrice(Long opportunityId) {
        if (opportunityId == null) {
            return null;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT COALESCE(op.agreed_price, (SELECT q.channel_settlement_amount FROM channel_quote_version q"
                        + " WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id AND q.deleted=0"
                        + " AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)) AS agreed"
                        + " FROM channel_opportunity op WHERE op.id=? AND op.tenant_id=? AND op.deleted=0",
                opportunityId, tenant());
        if (rows.isEmpty()) {
            return null;
        }
        Object value = rows.get(0).get("agreed");
        return value == null ? null : new BigDecimal(String.valueOf(value));
    }

    private String actorText() { return businessGuard.actor().toString(); }
}
