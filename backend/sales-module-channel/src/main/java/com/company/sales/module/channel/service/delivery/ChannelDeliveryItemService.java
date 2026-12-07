package com.company.sales.module.channel.service.delivery;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 开发与实施「交付修改 / 任务池」（二期 §2.3）。
 *
 * <p>核心是<b>范围门禁</b>：客户在开发测试期提的东西必须分类，
 * {@code new_feature} 或累计微调超过预算人天 15% 时锁成 {@code pending_decision}，
 * 研发不能直接开工，必须由商务/总控选出口——转正式变更（收钱）或批准免费赠送（单独记 {@code gifted_man_days}，
 * 不算研发超支）。
 */
@Service
public class ChannelDeliveryItemService {

    /** 事项类型 → 中文（导出与客户回复用） */
    private static final Map<String, String> KIND_LABELS = new java.util.HashMap<>();
    static {
        KIND_LABELS.put("impl_task", "实施任务");
        KIND_LABELS.put("bug", "缺陷修复");
        KIND_LABELS.put("minor_tweak", "沟通微调");
        KIND_LABELS.put("new_feature", "新增功能");
    }

    private static final Map<String, String> STATUS_LABELS = new java.util.HashMap<>();
    static {
        STATUS_LABELS.put("todo", "待处理");
        STATUS_LABELS.put("doing", "处理中");
        STATUS_LABELS.put("to_verify", "待验证");
        STATUS_LABELS.put("closed", "已关闭");
    }

    private static final List<String> KINDS = List.of("impl_task", "bug", "minor_tweak", "new_feature");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 列表（项目内） */
    public List<Map<String, Object>> list(Long projectId, String status) {
        businessGuard.requirePermission("channel:delivery-item:query");
        // 能打开这个项目才给看（行级权限）；被指派人经由 visibility 里的交付事项分支放行
        requireProjectVisible(projectId);
        return jdbcTemplate.queryForList("SELECT i.*, u.nickname AS assignee_name"
                        + " FROM channel_delivery_item i"
                        + " LEFT JOIN system_users u ON u.id=i.assignee_user_id AND u.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND i.project_id=?"
                        + " AND (? IS NULL OR i.status=?)"
                        + " ORDER BY i.status='closed', i.id DESC",
                ChannelTenantContext.tenantId(), projectId, status, status);
    }

    /** 指派给我的（研发/实施个人工作台） */
    public List<Map<String, Object>> mine() {
        businessGuard.requirePermission("channel:delivery-item:query");
        // 带上关联商机编号：工作台的风险列表点「看研发 / 看问题」要按商机打开项目详情，
        // 内部项目（没有商机）返回 null，前端据此不亮一个点了没反应的按钮
        return jdbcTemplate.queryForList("SELECT i.*, p.name AS project_name, p.opportunity_id"
                        + " FROM channel_delivery_item i"
                        + " LEFT JOIN channel_project p ON p.id=i.project_id AND p.tenant_id=i.tenant_id AND p.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND i.assignee_user_id=?"
                        + " AND i.status<>'closed' ORDER BY i.due_date IS NULL, i.due_date, i.id",
                ChannelTenantContext.tenantId(), businessGuard.actor());
    }

    /**
     * 登记一条（可批量）。
     *
     * <p>范围门禁自动判定：{@code new_feature} 直接锁；{@code minor_tweak} 累计超阈值也锁。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Long> create(CreateRequest request) {
        businessGuard.requirePermission("channel:delivery-item:create");
        Map<String, Object> project = loadProject(request.projectId());
        Long opportunityId = number(project.get("opportunity_id"));
        businessGuard.lockProjectForDelivery(request.projectId());

        List<Long> ids = new ArrayList<>();
        for (ItemInput input : request.items()) {
            if (input.kind() == null || !KINDS.contains(input.kind())) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), "事项类型只能选实施任务、缺陷修复、沟通微调或新增功能");
            }
            if (StrUtil.isBlank(input.title())) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), "每条事项都要写标题");
            }
            businessGuard.amount(input.estimatedManDays() == null ? BigDecimal.ZERO : input.estimatedManDays(), false);
            String gate = gateStatus(request.projectId(), input.kind(), input.estimatedManDays());
            String actor = String.valueOf(businessGuard.actor());
            // 批量登记时更要用 KeyHolder：连续 INSERT 后取 LAST_INSERT_ID() 一旦落到别的连接，
            // 返回的编号就会张冠李戴（勾了几条、后面跟进就挂到别的交付事项上）。
            ids.add(com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_delivery_item(project_id, opportunity_id, milestone_id, source_inbox_id,"
                            + " code, title, description, file_ids, item_kind, scope_gate_status, assignee_user_id,"
                            + " verifier_user_id, estimated_man_days, due_date, status, lock_version, creator, updater, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0,?,?,?)",
                    request.projectId(), opportunityId, input.milestoneId(), request.sourceInboxId(),
                    "DLV-" + request.projectId() + "-" + (System.currentTimeMillis() % 100000000),
                    StrUtil.maxLength(StrUtil.trim(input.title()), 290), input.description(), input.fileIds(),
                    input.kind(), gate, input.assigneeUserId(), input.verifierUserId(),
                    input.estimatedManDays() == null ? new BigDecimal("0.50") : input.estimatedManDays(),
                    input.dueDate() == null ? null : java.sql.Date.valueOf(input.dueDate()),
                    "todo", actor, actor, ChannelTenantContext.tenantId()));
        }
        if (opportunityId != null) {
            businessGuard.record(opportunityId, "project", request.projectId(), "delivery_item_create",
                    null, Map.of("count", ids.size()), "登记交付事项 " + ids.size() + " 条");
        }
        return ids;
    }

    /**
     * 收件箱采纳专用：把一条现场拆出的事项登记进交付池。
     *
     * <p>四期修复：原来收件箱采纳交付卡直接调 {@link #create}，而 create 一进来就校验
     * {@code channel:delivery-item:create} 和 {@code lockProjectForDelivery}——
     * 现场实施 / 研发只有「流转」权，没有派单创建权，也不是项目 PM，点「确认入库」必然 403。
     *
     * <p>这里**不再**校验派单权限（调用方 {@code ChannelInboxAdoptService} 已验过
     * {@code channel:inbox:adopt} + 本单关系），但**照常**校验项目属于本单、照常跑范围门禁，
     * 让「客户要的新功能」进池后同样会被锁住等待拍板。
     *
     * @param projectId 交付项目
     * @param opportunityId 期望归属的商机（必须与项目所属商机一致）
     * @param inboxId 来源收件编号
     * @param kind 事项类型（minor_tweak / new_feature / bug / impl_task）
     * @param title 标题
     * @param description 说明
     * @param manDays 预估人天
     * @return 新建事项编号
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFromInbox(Long projectId, Long opportunityId, Long inboxId,
                                String kind, String title, String description, BigDecimal manDays) {
        Map<String, Object> project = loadProject(projectId);
        Long projectOpportunityId = number(project.get("opportunity_id"));
        if (opportunityId != null && !opportunityId.equals(projectOpportunityId)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "交付项目不属于这个商机");
        }
        if (kind == null || !KINDS.contains(kind)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "事项类型不合法");
        }
        if (StrUtil.isBlank(title)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "事项标题不能为空");
        }
        businessGuard.amount(manDays == null ? BigDecimal.ZERO : manDays, false);
        // 范围门禁照常跑：新增功能进池即锁，微调累计超阈值也锁
        String gate = gateStatus(projectId, kind, manDays);
        String actor = String.valueOf(businessGuard.actor());
        Long id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_delivery_item(project_id, opportunity_id, milestone_id, source_inbox_id,"
                        + " code, title, description, file_ids, item_kind, scope_gate_status, assignee_user_id,"
                        + " verifier_user_id, estimated_man_days, due_date, status, lock_version, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0,?,?,?)",
                projectId, projectOpportunityId, null, inboxId,
                "DLV-" + projectId + "-" + (System.currentTimeMillis() % 100000000),
                StrUtil.maxLength(StrUtil.trim(title), 290), description, null,
                kind, gate, null, null,
                manDays == null ? new BigDecimal("0.50") : manDays,
                null, "todo", actor, actor, ChannelTenantContext.tenantId());
        if (projectOpportunityId != null) {
            businessGuard.record(projectOpportunityId, "project", projectId, "delivery_item_from_inbox",
                    null, Map.of("itemId", id, "inboxId", inboxId), "收件箱采纳交付事项");
        }
        return id;
    }

    /** 流转：todo → doing → to_verify → closed */
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(StatusRequest request) {
        // 流转同时认「派单权限」与「流转权限」：研发/实施只有后者
        if (!businessGuard.hasPermission("channel:delivery-item:update")
                && !businessGuard.hasPermission("channel:delivery-item:update-status")) {
            businessGuard.requirePermission("channel:delivery-item:update-status");
        }
        Map<String, Object> item = loadItem(request.id());
        Long projectId = number(item.get("project_id"));
        // 被指派的研发/实施通常没有商机写权限：只要这条是派给自己的，就允许流转
        Long assignee = number(item.get("assignee_user_id"));
        boolean self = assignee != null && assignee.equals(businessGuard.actor());
        // 不管是不是本人：先做项目可见性校验（被指派人经由 visibility 的交付事项分支通过）
        requireProjectVisible(projectId);
        if (!self) {
            businessGuard.lockProjectForDelivery(projectId);
        }
        String current = String.valueOf(item.get("status"));
        String target = request.status();
        Map<String, String> allowed = Map.of("todo", "doing", "doing", "to_verify", "to_verify", "closed");
        if (!Objects.equals(allowed.get(current), target)) {
            throw exception(INVALID_STATE);
        }
        // 范围门禁未拍板前不允许开工
        if ("doing".equals(target) && "pending_decision".equals(item.get("scope_gate_status"))) {
            throw new ServiceException(INVALID_STATE.getCode(), "这项超出合同范围待拍板，拍板前不能开工");
        }
        BigDecimal actual = request.actualManDays();
        if ("closed".equals(target) && actual == null) {
            actual = (BigDecimal) item.get("estimated_man_days");
        }
        jdbcTemplate.update("UPDATE channel_delivery_item SET status=?, actual_man_days=COALESCE(?,actual_man_days),"
                        + " closed_time=CASE WHEN ? THEN NOW() ELSE closed_time END,"
                        + " lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                target, actual, "closed".equals(target), String.valueOf(businessGuard.actor()),
                request.id(), ChannelTenantContext.tenantId());
    }

    /**
     * 范围拍板：出口 A 转正式变更 / 出口 B 批准免费赠送（计入 gifted_man_days）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void decideGate(GateRequest request) {
        businessGuard.requirePermission("channel:delivery-item:gate");
        Map<String, Object> item = loadItem(request.id());
        Long projectId = number(item.get("project_id"));
        businessGuard.lockProjectForDelivery(projectId);
        if (!"pending_decision".equals(item.get("scope_gate_status"))) {
            throw exception(INVALID_STATE);
        }
        String actor = String.valueOf(businessGuard.actor());
        BigDecimal manDays = (BigDecimal) item.get("estimated_man_days");
        if ("free_gift".equals(request.outcome())) {
            jdbcTemplate.update("UPDATE channel_delivery_item SET scope_gate_status='approved_free_gift',"
                            + " gate_decided_by=?, gate_decided_time=?, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                    businessGuard.actor(), LocalDateTime.now(), actor, request.id(), ChannelTenantContext.tenantId());
            jdbcTemplate.update("UPDATE channel_project SET gifted_man_days=gifted_man_days+?,"
                            + " lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                    manDays, actor, projectId, ChannelTenantContext.tenantId());
        } else if ("formal_change".equals(request.outcome())) {
            if (request.changeId() == null) {
                throw exception(INVALID_REFERENCE, "转正式变更需要先建好变更单");
            }
            jdbcTemplate.update("UPDATE channel_delivery_item SET scope_gate_status='to_formal_change',"
                            + " linked_change_id=?, gate_decided_by=?, gate_decided_time=?, updater=?"
                            + " WHERE id=? AND tenant_id=? AND deleted=0",
                    request.changeId(), businessGuard.actor(), LocalDateTime.now(), actor,
                    request.id(), ChannelTenantContext.tenantId());
        } else {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "出口只能是「转正式变更」或「批准免费赠送」");
        }
        Long opportunityId = number(item.get("opportunity_id"));
        if (opportunityId != null) {
            businessGuard.record(opportunityId, "project", projectId, "delivery_item_gate",
                    Map.of("gate", "pending_decision"), Map.of("outcome", request.outcome()),
                    "范围拍板：" + ("free_gift".equals(request.outcome()) ? "免费赠送" : "转正式变更"));
        }
    }

    /** 交期风险：里程碑计划完成日 ≤ 3 天且名下仍有未关闭事项 */
    public List<Map<String, Object>> dueRisks(Long projectId) {
        businessGuard.requirePermission("channel:delivery-item:query");
        requireProjectVisible(projectId);
        return jdbcTemplate.queryForList("SELECT a.id AS milestone_id, a.name AS milestone_name, a.planned_date,"
                        + " COUNT(i.id) AS open_count"
                        + " FROM channel_acceptance a"
                        + " JOIN channel_delivery_item i ON i.milestone_id=a.id AND i.tenant_id=a.tenant_id"
                        + " AND i.deleted=0 AND i.status<>'closed'"
                        + " WHERE a.tenant_id=? AND a.deleted=0 AND a.project_id=? AND a.status<>'passed'"
                        + " AND a.planned_date IS NOT NULL AND a.planned_date <= DATE_ADD(CURDATE(), INTERVAL 3 DAY)"
                        + " GROUP BY a.id, a.name, a.planned_date ORDER BY a.planned_date",
                ChannelTenantContext.tenantId(), projectId);
    }

    /**
     * 生成脱敏版客户同步清单：剥离人天、内部备注、谁写的 Bug、成本与赠送标记。
     */
    public Map<String, String> customerReply(Long projectId) {
        businessGuard.requirePermission("channel:delivery-item:query");
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT title, item_kind, status, due_date FROM channel_delivery_item"
                        + " WHERE tenant_id=? AND deleted=0 AND project_id=? AND status IN ('todo','doing','to_verify')"
                        + " ORDER BY item_kind, id", ChannelTenantContext.tenantId(), projectId);
        // 已关闭 = 内部验收通过，对客户说「已完成」；待验证 = 改完了等客户验，才是「待您验证」
        List<Map<String, Object>> closed = jdbcTemplate.queryForList(
                "SELECT title FROM channel_delivery_item WHERE tenant_id=? AND deleted=0 AND project_id=?"
                        + " AND status='closed' ORDER BY closed_time DESC LIMIT 20",
                ChannelTenantContext.tenantId(), projectId);

        StringBuilder text = new StringBuilder();
        if (!closed.isEmpty()) {
            text.append("【已完成】\n");
            for (Map<String, Object> row : closed) {
                text.append("· ").append(row.get("title")).append('\n');
            }
            text.append('\n');
        }
        List<Map<String, Object>> toVerify = items.stream()
                .filter(row -> "to_verify".equals(String.valueOf(row.get("status")))).toList();
        if (!toVerify.isEmpty()) {
            text.append("【已改好，待您验证】\n");
            for (Map<String, Object> row : toVerify) {
                text.append("· ").append(row.get("title")).append('\n');
            }
            text.append('\n');
        }
        List<Map<String, Object>> doing = items.stream()
                .filter(row -> List.of("todo", "doing").contains(String.valueOf(row.get("status")))).toList();
        if (!doing.isEmpty()) {
            text.append("【处理中】\n");
            for (Map<String, Object> row : doing) {
                text.append("· ").append(row.get("title"));
                if (row.get("due_date") != null) {
                    text.append("（预计 ").append(row.get("due_date")).append(" 前完成）");
                }
                text.append('\n');
            }
            text.append('\n');
        }
        List<Map<String, Object>> extra = items.stream()
                .filter(row -> "new_feature".equals(row.get("item_kind"))).toList();
        if (!extra.isEmpty()) {
            text.append("【涉及新增范围，待贵方确认】\n");
            for (Map<String, Object> row : extra) {
                text.append("· ").append(row.get("title")).append('\n');
            }
        }
        Map<String, String> result = new LinkedHashMap<>();
        result.put("text", text.toString().trim());
        return result;
    }

    /** 客户核对表导出数据（脱敏：无人天/成本/内部人） */
    public List<com.company.sales.module.channel.controller.admin.delivery.vo.DeliveryItemCustomerExportVO>
            customerExportRows(Long projectId) {
        businessGuard.requirePermission("channel:delivery-item:query");
        requireProjectVisible(projectId);
        List<com.company.sales.module.channel.controller.admin.delivery.vo.DeliveryItemCustomerExportVO> rows =
                new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT title, item_kind, status, due_date FROM channel_delivery_item"
                        + " WHERE tenant_id=? AND deleted=0 AND project_id=? ORDER BY item_kind, id",
                ChannelTenantContext.tenantId(), projectId)) {
            var vo = new com.company.sales.module.channel.controller.admin.delivery.vo.DeliveryItemCustomerExportVO();
            vo.setKind(KIND_LABELS.getOrDefault(String.valueOf(row.get("item_kind")), "事项"));
            vo.setTitle(String.valueOf(row.get("title")));
            vo.setStatus(STATUS_LABELS.getOrDefault(String.valueOf(row.get("status")), "处理中"));
            vo.setDueDate(row.get("due_date") == null ? "" : String.valueOf(row.get("due_date")));
            rows.add(vo);
        }
        return rows;
    }

    /** 门禁判定：新增功能直接锁；微调累计超阈值也锁 */
    private String gateStatus(Long projectId, String kind, BigDecimal manDays) {
        if ("new_feature".equals(kind)) {
            return "pending_decision";
        }
        if (!"minor_tweak".equals(kind)) {
            return "not_required";
        }
        Map<String, Object> project = loadProject(projectId);
        BigDecimal budget = (BigDecimal) project.get("budget_man_days");
        if (budget == null || budget.signum() <= 0) {
            return "not_required";
        }
        BigDecimal limit = (BigDecimal) project.get("free_tweak_ratio_limit");
        BigDecimal ratio = limit == null ? new BigDecimal("15") : limit;
        BigDecimal used = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(estimated_man_days),0)"
                        + " FROM channel_delivery_item WHERE tenant_id=? AND deleted=0 AND project_id=?"
                        + " AND item_kind='minor_tweak'", BigDecimal.class, ChannelTenantContext.tenantId(), projectId);
        BigDecimal after = (used == null ? BigDecimal.ZERO : used).add(manDays == null ? BigDecimal.ZERO : manDays);
        BigDecimal threshold = budget.multiply(ratio).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        return after.compareTo(threshold) > 0 ? "pending_decision" : "not_required";
    }

    /** 项目可见性：复用商机可见范围（含二期「被指派实施/研发」分支） */
    private void requireProjectVisible(Long projectId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_project p JOIN channel_opportunity op"
                        + " ON op.id=p.opportunity_id AND op.tenant_id=p.tenant_id AND op.deleted=0"
                        + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND " + businessGuard.visibility("op", false),
                Integer.class, projectId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    private Map<String, Object> loadProject(Long projectId) {
        return jdbcTemplate.queryForList("SELECT id, name, opportunity_id, budget_man_days, free_tweak_ratio_limit,"
                        + " gifted_man_days FROM channel_project WHERE id=? AND tenant_id=? AND deleted=0",
                        projectId, ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(PROJECT_NOT_EXISTS));
    }

    /**
     * 行内改责任人 / 截止日后的时间线留痕（由 {@link ChannelDeliveryItemQuickService} 调）。
     * 用与登记 / 拍板同一套 record：before/after 快照、操作人、租户都由它统一处理。
     */
    public void recordQuickAssign(Map<String, Object> item, Long assigneeUserId, String dueDate) {
        Long opportunityId = number(item.get("opportunity_id"));
        Long projectId = number(item.get("project_id"));
        businessGuard.record(opportunityId, "project", projectId, "delivery_item_assign",
                Map.of("assigneeUserId", String.valueOf(item.get("assignee_user_id")),
                        "dueDate", String.valueOf(item.get("due_date"))),
                Map.of("assigneeUserId", String.valueOf(assigneeUserId), "dueDate", String.valueOf(dueDate)),
                "行内改交付事项责任人 / 截止日");
    }

    /** 行内快改服务（指派 / 改截止日 / 一键流转）复用这一条取数，规则与主流程一致 */
    public Map<String, Object> loadItemForQuick(Long id) {
        return loadItem(id);
    }

    private Map<String, Object> loadItem(Long id) {
        return jdbcTemplate.queryForList("SELECT * FROM channel_delivery_item WHERE id=? AND tenant_id=? AND deleted=0",
                        id, ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    /** 登记入参 */
    public record CreateRequest(Long projectId, Long sourceInboxId, List<ItemInput> items) {
    }

    public record ItemInput(String kind, String title, String description, String fileIds,
                            Long milestoneId, Long assigneeUserId, Long verifierUserId,
                            BigDecimal estimatedManDays, LocalDate dueDate) {
    }

    /** 行内指派 / 改截止日（只动这两格；空值表示清空） */
    public record AssignRequest(@jakarta.validation.constraints.NotNull Long id, Long assigneeUserId, String dueDate) {
    }

    /** 行内一键流转：target 必须是下一步（todo→doing→to_verify→closed） */
    public record AdvanceRequest(@jakarta.validation.constraints.NotNull Long id,
                                 @jakarta.validation.constraints.NotBlank String status, BigDecimal actualManDays) {
    }

    public record StatusRequest(Long id, String status, BigDecimal actualManDays) {
    }

    public record GateRequest(Long id, String outcome, Long changeId) {
    }
}
