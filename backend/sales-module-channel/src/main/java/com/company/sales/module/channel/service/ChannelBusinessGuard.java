package com.company.sales.module.channel.service;

import com.company.sales.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import com.company.sales.module.channel.dal.mysql.event.EventMapper;
import com.company.sales.module.system.api.permission.PermissionApi;
import com.company.sales.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Component
public class ChannelBusinessGuard {

    private static final Set<String> TABLES = Set.of("channel_opportunity", "channel_contract", "channel_receipt",
            "channel_receivable_plan", "channel_receipt_allocation", "channel_requirement", "channel_follow_up",
            "channel_solution_version", "channel_quote_version");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private EventMapper eventMapper;

    public Long actor() {
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        if (actorId == null) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
        return actorId;
    }

    /** 当前操作者；系统任务（无登录用户）返回 0，供定时任务写 updater/creator 用 */
    public Long actorOrSystem() {
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        return actorId == null ? 0L : actorId;
    }

    public void requirePermission(String permission) {
        if (!permissionApi.hasAnyPermissions(actor(), permission)) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    /** 是否有权限（不抛异常）：供列表类接口按权限降级使用（如商机列表没有欠款权限时不显示欠款列） */
    public boolean hasPermission(String permission) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return userId != null && permissionApi.hasAnyPermissions(userId, permission);
    }

    public Long ownerDept(Long userId) {
        adminUserApi.validateUser(userId);
        var user = adminUserApi.getUser(userId);
        if (user == null || user.getDeptId() == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        return user.getDeptId();
    }

    public void assignment(Long ownerUserId, Long ownerDeptId) {
        DeptDataPermissionRespDTO scope = scope(actor());
        if (Objects.equals(actor(), ownerUserId) || (scope != null && (Boolean.TRUE.equals(scope.getAll())
                || (scope.getDeptIds() != null && scope.getDeptIds().contains(ownerDeptId))))) {
            return;
        }
        throw exception(BUSINESS_ACCESS_DENIED);
    }

    public void referenceCount(String table, String column, Long id) {
        if (!table.matches("channel_[a-z_]+") || !column.matches("[a-z_]+")) {
            throw new IllegalArgumentException("Invalid reference metadata");
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column
                + "=? AND tenant_id=? AND deleted=b'0'", Long.class, id, ChannelTenantContext.tenantId());
        if (count != null && count > 0) {
            throw exception(RECORD_REFERENCED);
        }
    }

    public void task(Long taskId, Long opportunityId) {
        if (taskId == null) {
            return;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_task WHERE id=? AND opportunity_id=?"
                + " AND tenant_id=? AND deleted=b'0'", Long.class, taskId, opportunityId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void requireSignedParties(Long contractId) {
        List<String> roles = jdbcTemplate.queryForList("SELECT role FROM channel_contract_party WHERE contract_id=?"
                + " AND tenant_id=? AND deleted=b'0'", String.class, contractId, ChannelTenantContext.tenantId());
        if (!roles.contains("buyer") || !roles.contains("seller")) {
            throw exception(CONFIRMATION_REQUIRED);
        }
    }

    public void contractParty(Long contractId, Long partyId, String role, Long contactId) {
        if (!Set.of("buyer", "seller", "payer", "payee").contains(role)) {
            throw exception(INVALID_CONFIGURATION);
        }
        String name = jdbcTemplate.queryForObject("SELECT name FROM channel_party WHERE id=? AND tenant_id=?"
                + " AND deleted=b'0' FOR UPDATE", String.class, partyId, ChannelTenantContext.tenantId());
        if (contactId != null) {
            Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party_contact WHERE id=?"
                    + " AND party_id=? AND tenant_id=? AND deleted=b'0'", Long.class, contactId, partyId,
                    ChannelTenantContext.tenantId());
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
        jdbcTemplate.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,contact_id,tenant_id,creator,updater)"
                + " VALUES(?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE name_snapshot=?,contact_id=?,deleted=b'0',updater=?",
                contractId, partyId, role, name, contactId, ChannelTenantContext.tenantId(), actor().toString(),
                actor().toString(), name, contactId, actor().toString());
    }

    public void contractRelation(Long upstreamId, Long ownId, String remark) {
        jdbcTemplate.update("INSERT INTO channel_contract_relation(upstream_contract_id,own_contract_id,remark,tenant_id,creator,updater)"
                + " VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE remark=?,deleted=b'0',updater=?",
                upstreamId, ownId, remark, ChannelTenantContext.tenantId(), actor().toString(), actor().toString(),
                remark, actor().toString());
    }

    public void acceptance(Long acceptanceId, Long contractId, String triggerType) {
        if (Set.of("date", "signing").contains(triggerType)) {
            if (acceptanceId != null) {
                throw exception(INVALID_REFERENCE);
            }
            return;
        }
        if (acceptanceId == null) {
            if ("acceptance".equals(triggerType)) {
                throw exception(INVALID_REFERENCE);
            }
            return;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_acceptance acceptance"
                + " JOIN channel_project project ON project.id=acceptance.project_id AND project.tenant_id=acceptance.tenant_id"
                + " WHERE acceptance.id=? AND project.own_contract_id=? AND acceptance.tenant_id=?"
                + " AND acceptance.deleted=b'0' AND project.deleted=b'0'", Long.class, acceptanceId, contractId,
                ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void adjustment(Long adjustmentId, Long contractId) {
        if (adjustmentId == null) {
            return;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract_adjustment WHERE id=?"
                + " AND contract_id=? AND status='confirmed' AND tenant_id=? AND deleted=b'0'", Long.class,
                adjustmentId, contractId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /**
     * 获取用户的数据权限范围，并在同一次 HTTP 请求内缓存，避免每次构建可见性条件都调用权限 API。
     * 非请求线程（定时任务、单元测试）直接调用，不缓存，保证行为一致。
     */
    private DeptDataPermissionRespDTO scope(Long userId) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return permissionApi.getDeptDataPermission(userId);
        }
        String key = ChannelBusinessGuard.class.getName() + ".scope." + userId;
        Object cached = attributes.getAttribute(key, RequestAttributes.SCOPE_REQUEST);
        if (cached instanceof DeptDataPermissionRespDTO dto) {
            return dto;
        }
        DeptDataPermissionRespDTO scope = permissionApi.getDeptDataPermission(userId);
        if (scope != null) {
            attributes.setAttribute(key, scope, RequestAttributes.SCOPE_REQUEST);
        }
        return scope;
    }

    /**
     * 主体可见性：本人负责的，或本人能在某个可见商机里看到的主体（与数据权限规则同一口径）。
     * 供直连 SQL 的列表（渠道与客户）复用，避免绕过数据权限。
     */
    public String partyVisibility(String alias) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            return "1=1";
        }
        String visibility = visibility("party_scope_op", false);
        return "(" + alias + ".owner_user_id=" + userId
                + " OR EXISTS (SELECT 1 FROM channel_opportunity_party channel_scope_link"
                + " JOIN channel_opportunity party_scope_op ON party_scope_op.id=channel_scope_link.opportunity_id"
                + " AND party_scope_op.tenant_id=channel_scope_link.tenant_id"
                + " WHERE channel_scope_link.party_id=" + alias + ".id AND channel_scope_link.tenant_id="
                + ChannelTenantContext.tenantId()
                + " AND channel_scope_link.deleted=0 AND party_scope_op.deleted=0 AND " + visibility + "))";
    }

    /**
     * 内部项目（没有商机）的可见范围：项目负责人本人，以及有「研发查看」权限的人。
     * 内部项目不能因为没有商机就变成所有人可见或所有人不可见。
     */
    public String internalProjectVisibility(String alias) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null || hasPermission("channel:project-dev:query")) {
            return "1=1";
        }
        return "(" + alias + ".owner_user_id=" + userId + ")";
    }

    public String visibility(String alias, boolean write) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            // 系统任务（如定时提醒）无登录用户，不按用户范围过滤，由租户维度隔离
            return "1=1";
        }
        DeptDataPermissionRespDTO scope = scope(userId);
        if (scope != null && Boolean.TRUE.equals(scope.getAll())) {
            return "1=1";
        }
        String predicate = alias + ".owner_user_id=" + userId;
        if (scope != null && scope.getDeptIds() != null && !scope.getDeptIds().isEmpty()) {
            String departments = scope.getDeptIds().stream().map(String::valueOf).collect(Collectors.joining(","));
            predicate += " OR " + alias + ".owner_dept_id IN (" + departments + ")";
        }
        predicate += " OR EXISTS (SELECT 1 FROM channel_opportunity_member channel_scope_member WHERE "
                + "channel_scope_member.opportunity_id=" + alias + ".id AND channel_scope_member.tenant_id="
                + ChannelTenantContext.tenantId() + " AND channel_scope_member.deleted=b'0'"
                + " AND channel_scope_member.user_id=" + userId;
        if (write) {
            predicate += " AND channel_scope_member.access_level='write'";
        }
        return "(" + predicate + "))";
    }

    public void requireOpportunity(Long opportunityId, boolean write) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE id=?"
                + " AND tenant_id=? AND deleted=b'0' AND " + visibility("channel_scope_op", write),
                Long.class, opportunityId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    public void lockOpportunity(Long opportunityId) {
        requireOpportunity(opportunityId, true);
        lock("channel_opportunity", opportunityId);
    }

    public void lock(String table, Long id) {
        if (!TABLES.contains(table)) {
            throw new IllegalArgumentException("Unsupported business table");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Business locks require a transaction");
        }
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM " + table
                + " WHERE id=? AND tenant_id=? AND deleted=b'0' FOR UPDATE", Long.class,
                id, ChannelTenantContext.tenantId());
        if (ids.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public int version(Integer expected, Integer actual) {
        if (expected == null || expected < 0) {
            throw exception(VERSION_REQUIRED);
        }
        if (!Objects.equals(expected, actual)) {
            throw exception(VERSION_CONFLICT);
        }
        return expected;
    }

    public void amount(BigDecimal amount, boolean positive) {
        if (amount == null || amount.compareTo(new BigDecimal("9999999999999999.99")) > 0
                || amount.stripTrailingZeros().scale() > 2 || (positive ? amount.signum() <= 0 : amount.signum() < 0)) {
            throw exception(INVALID_AMOUNT);
        }
    }

    public void currency(String currency) {
        if (!"CNY".equals(currency)) {
            throw exception(INVALID_AMOUNT);
        }
    }

    public void attachments(String json) {
        attachments(json, null);
    }

    /**
     * 校验附件编号列表。
     *
     * <p>格式与存在性对全部附件校验；「上传人必须是当前用户」只针对本次新增的附件，
     * 记录上已有的附件（可能由其他协作者上传）原样保留，避免协作者编辑或签署时被拒。
     *
     * @param json 本次提交的附件编号 JSON 数组
     * @param existingJson 记录上已保存的附件编号 JSON 数组，新建时传 null
     */
    public void attachments(String json, String existingJson) {
        if (json == null || json.isBlank()) {
            return;
        }
        Set<Long> existing = parseAttachmentIds(existingJson);
        List<?> ids;
        try {
            ids = JsonUtils.parseObject(json, List.class);
            if (ids == null || ids.stream().anyMatch(id -> !(id instanceof Number)
                    || new BigDecimal(id.toString()).scale() > 0 || ((Number) id).longValue() <= 0)) {
                throw exception(INVALID_CONFIGURATION);
            }
        } catch (Exception error) {
            throw exception(INVALID_CONFIGURATION);
        }
        for (Object value : ids) {
            long fileId = ((Number) value).longValue();
            List<String> creators = jdbcTemplate.queryForList("SELECT creator FROM infra_file WHERE id=? AND deleted=0",
                    String.class, fileId);
            if (creators.size() != 1 || (!existing.contains(fileId) && !Objects.equals(creators.get(0), actor().toString()))) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    private Set<Long> parseAttachmentIds(String json) {
        if (json == null || json.isBlank()) {
            return Set.of();
        }
        try {
            List<?> ids = JsonUtils.parseObject(json, List.class);
            return ids == null ? Set.of() : ids.stream().filter(Number.class::isInstance)
                    .map(id -> ((Number) id).longValue()).collect(Collectors.toSet());
        } catch (Exception error) {
            return Set.of();
        }
    }

    public BigDecimal allocated(String column, Long id) {
        if (!Set.of("receipt_id", "receivable_plan_id").contains(column)) {
            throw new IllegalArgumentException("Unsupported allocation key");
        }
        return jdbcTemplate.queryForList("SELECT amount FROM channel_receipt_allocation WHERE " + column
                + "=? AND tenant_id=? AND deleted=b'0' AND status='active' FOR UPDATE", BigDecimal.class,
                id, ChannelTenantContext.tenantId()).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal planned(Long contractId) {
        return jdbcTemplate.queryForList("SELECT amount FROM channel_receivable_plan WHERE contract_id=? AND tenant_id=?"
                + " AND deleted=b'0' AND status='active' FOR UPDATE", BigDecimal.class,
                contractId, ChannelTenantContext.tenantId()).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal effectiveAmount(Long contractId, BigDecimal baseAmount) {
        BigDecimal adjustments = jdbcTemplate.queryForList("SELECT amount_delta FROM channel_contract_adjustment"
                + " WHERE contract_id=? AND tenant_id=? AND deleted=b'0' AND status='confirmed' FOR UPDATE", BigDecimal.class,
                contractId, ChannelTenantContext.tenantId()).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return baseAmount == null ? null : baseAmount.add(adjustments);
    }

    public void contact(Long contactId, Long opportunityId) {
        if (contactId == null) {
            return;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party_contact contact"
                + " JOIN channel_opportunity_party party ON party.party_id=contact.party_id AND party.tenant_id=contact.tenant_id"
                + " WHERE contact.id=? AND party.opportunity_id=? AND contact.tenant_id=?"
                + " AND contact.deleted=b'0' AND party.deleted=b'0'", Long.class,
                contactId, opportunityId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void channel(Long partyId, Long opportunityId) {
        if (partyId == null) {
            return;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity_party"
                + " WHERE party_id=? AND opportunity_id=? AND role='channel' AND tenant_id=? AND deleted=b'0'", Long.class,
                partyId, opportunityId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void record(Long opportunityId, String type, Long targetId, String action,
                       Object before, Object after, String summary) {
        record(opportunityId, type, targetId, action, before, after, summary, actor());
    }

    public void record(Long opportunityId, String type, Long targetId, String action,
                       Object before, Object after, String summary, Long actorUserId) {
        EventDO event = new EventDO();
        event.setOpportunityId(opportunityId);
        event.setTargetType(type);
        event.setTargetId(targetId);
        event.setAction(action);
        event.setActorUserId(actorUserId);
        event.setOccurredTime(LocalDateTime.now());
        event.setBeforeState(before == null ? null : JsonUtils.toJsonString(before));
        event.setAfterState(after == null ? null : JsonUtils.toJsonString(after));
        event.setSummary(summary);
        event.setRequestKey(UUID.randomUUID().toString());
        eventMapper.insert(event);
    }

    public void settleCollectionTasks(Long opportunityId, Long planId, boolean completed) {
        if (completed) {
            jdbcTemplate.update("UPDATE channel_task SET status='completed', completed_by=?, completed_time=?, result=?"
                    + ", lock_version=lock_version+1 WHERE tenant_id=? AND opportunity_id=? AND target_id=?"
                    + " AND target_type='receivable_plan' AND kind='overdue_receivable' AND deleted=b'0'"
                    + " AND status IN ('pending','processing')", actor(), LocalDateTime.now(), "应收已全部核销",
                    ChannelTenantContext.tenantId(), opportunityId, planId);
        } else {
            jdbcTemplate.update("UPDATE channel_task SET status='pending', completed_by=NULL, completed_time=NULL, result=NULL"
                    + ", lock_version=lock_version+1 WHERE tenant_id=? AND opportunity_id=? AND target_id=?"
                    + " AND target_type='receivable_plan' AND kind='overdue_receivable' AND deleted=b'0'"
                    + " AND status='completed' AND result='应收已全部核销'", ChannelTenantContext.tenantId(), opportunityId, planId);
        }
    }
}
