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
            "channel_solution_version", "channel_quote_version",
            // 二期：财务指令池要防重复开票/重复核销；收件箱采纳要走行锁防重复入库
            "channel_finance_instruction", "channel_inbox_item", "channel_delivery_item");

    @Resource
    private JdbcTemplate jdbcTemplate;
    /** 三期：财务可见起点过滤 / 项目级关系判定 */
    @Resource
    @org.springframework.context.annotation.Lazy
    private com.company.sales.module.channel.service.permission.ChannelAccessContext channelAccessContext;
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

    /**
     * 指定用户的权限判断（能力并集，多角取并集）。
     *
     * <p>后台定时任务（如每日简报推送）没有 HTTP 登录态，{@link #hasPermission(String)} 里的
     * {@code getLoginUserId()} 会返回 null，于是「老板/财务」这种人被判成无权限。按人判定时必须
     * 显式传 userId，绝不读请求级登录态。
     */
    public boolean hasPermission(Long userId, String permission) {
        return userId != null && userId > 0 && permissionApi.hasAnyPermissions(userId, permission);
    }

    /** 指定用户是否具备「财务经办能力」（与 {@link #hasFinanceCapability()} 同源的判据码）。 */
    public boolean hasFinanceCapability(Long userId) {
        return hasPermission(userId, "channel:payable:create");
    }

    public Long ownerDept(Long userId) {
        try {
            adminUserApi.validateUser(userId);
        } catch (com.company.sales.framework.common.exception.ServiceException error) {
            // 用户查询受数据权限约束：选了范围外的人做负责人时，原样报「用户不存在」会误导（e2e-full P2-3）。
            // 只改写「用户不存在」(1_002_003_003)，「用户已禁用」等其它原因原样抛出
            if (!Integer.valueOf(1_002_003_003).equals(error.getCode())) {
                throw error;
            }
            throw new com.company.sales.framework.common.exception.ServiceException(error.getCode(),
                    "选的负责人不存在，或不在你能分配的范围内（只能选自己或本部门的人）");
        }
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
        // 里程碑触发：必须指定一个属于该合同所在项目的里程碑
        if (!"milestone".equals(triggerType) || acceptanceId == null) {
            throw exception(INVALID_REFERENCE);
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
     * 获取用户的数据权限范围（供 ChannelAccessContext 判定主管部门范围，F-03）。
     */
    public DeptDataPermissionRespDTO dataScope(Long userId) {
        if (userId == null) {
            return null;
        }
        return scope(userId);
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

    /**
     * F-12/P1#3：财务台账 page/export 的「只看商务或纯财务」视图开关（请求级）。
     *
     * <p>开启时，读可见性会剔除「仅交付可见」的 OR 分支（交付事项指派 / 项目负责人 / 仓库提交），
     * 只保留商务（owner/成员/部门范围）与纯财务分支——这样分页/导出的 total 由数据库按同一谓词算出，
     * 不再是「先查全量再内存裁剪 total」导致分页错位。用 {@link #withFinanceReadScope} 包住 service 调用。
     */
    private static final String FINANCE_READ_SCOPE_ATTR =
            ChannelBusinessGuard.class.getName() + ".financeReadScope";

    /** 无请求上下文（定时任务/单测）时的线程内兜底开关，与请求属性同义。 */
    private static final ThreadLocal<Boolean> FINANCE_READ_SCOPE_LOCAL = new ThreadLocal<>();

    /** 在「只看商务或纯财务」视图下执行一段分页/导出查询（请求级开关；无请求时退化为线程内，finally 复原）。 */
    public <T> T withFinanceReadScope(java.util.function.Supplier<T> action) {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            Boolean previous = FINANCE_READ_SCOPE_LOCAL.get();
            FINANCE_READ_SCOPE_LOCAL.set(Boolean.TRUE);
            try {
                return action.get();
            } finally {
                if (previous == null) {
                    FINANCE_READ_SCOPE_LOCAL.remove();
                } else {
                    FINANCE_READ_SCOPE_LOCAL.set(previous);
                }
            }
        }
        Object previous = attrs.getAttribute(FINANCE_READ_SCOPE_ATTR,
                org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        attrs.setAttribute(FINANCE_READ_SCOPE_ATTR, Boolean.TRUE,
                org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                attrs.removeAttribute(FINANCE_READ_SCOPE_ATTR,
                        org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            } else {
                attrs.setAttribute(FINANCE_READ_SCOPE_ATTR, previous,
                        org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            }
        }
    }

    private boolean financeReadScope() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            return Boolean.TRUE.equals(attrs.getAttribute(FINANCE_READ_SCOPE_ATTR,
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST));
        }
        return Boolean.TRUE.equals(FINANCE_READ_SCOPE_LOCAL.get());
    }

    public String visibility(String alias, boolean write) {
        return visibility(alias, write, false);
    }

    /**
     * @param financeUpdate 读分支的财务可见性是否用派生表（仅当本语句 UPDATE/DELETE 财务本表时为 true，
     *                      规避 MySQL 1093 self-update-in-FROM）。写分支不引用财务本表，不受此参数影响。
     */
    public String visibility(String alias, boolean write, boolean financeUpdate) {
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
                + alias + ".tenant_id AND channel_scope_member.deleted=b'0'"
                + " AND channel_scope_member.user_id=" + userId;
        if (write) {
            predicate += " AND channel_scope_member.access_level='write'";
        }
        predicate += ")";
        if (!write) {
            // 三期 §2.1(2)：财务只看已进入合同/财务阶段的单子（过滤早期售前噪音）。
            // 用 OR 并集，所以同时兼任商务的财务，自己跑的早期商机仍然可见（走上面的 owner 分支）。
            // 财务可见分支：具备财务经办能力、且不是总控（总控走 scope.all / owner 分支，不需要再叠加）。
            // 不排除 presales——财务+商务兼职仍应看已进入合同阶段的单（能力并集）。
            if (hasFinanceCapability() && !hasPermission("channel:finance:secret")) {
                predicate = channelAccessContext.financeVisibility(alias, financeUpdate) + " OR " + predicate;
            }
        }
        // 注意：写可见性（write=true）<b>不再</b>并入财务分支。财务写（开票/到账/核销/应付/财务指令）
        // 一律走专用 {@link #requireOpportunityForFinance}/{@link #lockOpportunityForFinance}，
        // 避免纯财务用通用写可见性在已签单上通过 task:update / contract:update / party:update 等<b>非财务写</b>。
        if (!write && !financeReadScope()) {
            // 二期：被指派了交付事项的现场实施 / 研发也要能打开项目（否则派单后打不开详情）。
            // F-12/P1#3：财务台账 page/export 在 withFinanceReadScope 下会跳过这三段「仅交付可见」分支，
            // 只留商务与纯财务，total 才与数据库同谓词一致。
            predicate += " OR EXISTS (SELECT 1 FROM channel_delivery_item channel_scope_di"
                    + " WHERE channel_scope_di.opportunity_id=" + alias + ".id"
                    + " AND channel_scope_di.tenant_id=" + alias + ".tenant_id"
                    + " AND channel_scope_di.deleted=b'0' AND channel_scope_di.assignee_user_id=" + userId + ")";
            predicate += " OR EXISTS (SELECT 1 FROM channel_project channel_scope_proj"
                    + " WHERE channel_scope_proj.opportunity_id=" + alias + ".id"
                    + " AND channel_scope_proj.tenant_id=" + alias + ".tenant_id"
                    + " AND channel_scope_proj.deleted=0 AND channel_scope_proj.owner_user_id=" + userId + ")";
            predicate += " OR EXISTS (SELECT 1 FROM channel_dev_repository channel_scope_repo"
                    + " JOIN channel_dev_commit channel_scope_commit"
                    + " ON channel_scope_commit.repository_id=channel_scope_repo.id"
                    + " AND channel_scope_commit.tenant_id=channel_scope_repo.tenant_id"
                    + " WHERE channel_scope_repo.opportunity_id=" + alias + ".id"
                    + " AND channel_scope_repo.tenant_id=" + alias + ".tenant_id"
                    + " AND channel_scope_repo.deleted=0 AND channel_scope_commit.deleted=0"
                    + " AND (channel_scope_commit.user_id=" + userId
                    + " OR EXISTS (SELECT 1 FROM channel_dev_member_map channel_scope_map"
                    + " WHERE channel_scope_map.tenant_id=channel_scope_commit.tenant_id"
                    + " AND channel_scope_map.deleted=0 AND channel_scope_map.user_id=" + userId
                    + " AND LOWER(channel_scope_map.author_email)=LOWER(channel_scope_commit.author_email))))";
        }
        return "(" + predicate + ")";
    }

    /**
     * 是否具备「财务经办能力」（能力并集，不看是否兼商务）。
     *
     * <p>以<b>线上实测只有财务与总控持有</b>的 {@code channel:payable:create} 作判据（线上只读核验：
     * 该码仅 channel_boss + channel_finance 持有；{@code invoice:create} / {@code receipt:confirm} /
     * {@code receipt-allocation:allocate} 线上还有一个 {@code sales} 角色也持有，不能作判据）。
     * 这样「财务+商务兼职」不会被 presales 排除而丢失财务能力（能力取并集），也不会把线上 sales 误判为财务。
     */
    public boolean hasFinanceCapability() {
        return hasPermission("channel:payable:create");
    }

    /** 读可见性里的财务分支判据（旧名保留）：财务精神=财务经办能力。 */
    private boolean isFinanceOnly(Long userId) {
        return hasFinanceCapability();
    }

    /**
     * 兼容旧调用：是否是「纯财务」。
     *
     * @deprecated 改为按能力并集判定的 {@link #hasFinanceCapability}，不再排除 presales。
     */
    @Deprecated
    public boolean isPureFinance() {
        return hasFinanceCapability();
    }

    public void requireOpportunity(Long opportunityId, boolean write) {
        // F-03：租户口径统一走 ChannelTenantContext.tenantScope（单租户下含历史 0 租户），
        // 与 ChannelAccessContext.relation 判可见时用的租户一致，避免「可见但锁不到」的死按钮。
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE id=?"
                + " AND " + ChannelTenantContext.tenantScope("channel_scope_op") + " AND deleted=b'0' AND "
                + visibility("channel_scope_op", write),
                Long.class, opportunityId);
        if (count == null || count == 0) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    public void lockOpportunity(Long opportunityId) {
        requireOpportunity(opportunityId, true);
        lock("channel_opportunity", opportunityId);
    }

    /**
     * 财务写可见性校验（开票 / 到账 / 核销 / 应付 / 处理财务指令 / 合同调整 / 应收计划 / 平账等）。
     *
     * <p>与通用 {@code requireOpportunity(write)} 区分：只放「财务经办能力 + 已签/已终止本方合同
     * 或 pending 财务指令」，绝不放开只到售前阶段或未签合同的单子，也不把财务能力外溢到商务写。
     */
    public void requireOpportunityForFinance(Long opportunityId) {
        requireOpportunityForFinance(opportunityId, false);
    }

    /**
     * 财务写可见性校验（开票 / 到账 / 核销 / 应付 / 处理财务指令 / 合同调整 / 应收计划 / 平账等）。
     *
     * <p>放行口径（与前端 {@link com.company.sales.module.channel.service.permission.ChannelAccessContext#canWriteFinance}
     * 共用同一段 SQL，即 {@code financeWriteVisibility}）：具备财务经办能力，且商机命中
     * 「signed/terminated 本方合同，或<b>他人</b>发起的 pending 财务指令」（creator≠本人，防自升级）。
     * 另外仍并上通用商务写权限（owner / write 成员 / 部门范围 / 总控），供普通商务走财务经办流程。
     *
     * @param allowDraft 草稿开票等业务需要「未签合同也能先起草」的场景传 true：财务分支放宽到
     *                   financeReachable（合同 draft/pending_sign 也算）。仅 saveDraft 使用，有意放宽。
     */
    public void requireOpportunityForFinance(Long opportunityId, boolean allowDraft) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (hasFinanceCapability() && userId != null) {
            String financePredicate = allowDraft
                    ? channelAccessContext.financeVisibility("channel_scope_op", false)
                    : channelAccessContext.financeWriteVisibility("channel_scope_op", userId);
            Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE id=?"
                            + " AND " + ChannelTenantContext.tenantScope("channel_scope_op") + " AND deleted=b'0' AND ("
                            + financePredicate + ")",
                    Long.class, opportunityId);
            if (count != null && count > 0) {
                return;
            }
        }
        // 普通商务写成员 / 部门范围 / 总控走通用写可见性
        requireOpportunity(opportunityId, true);
    }

    /** 财务写：校验财务可见性并锁商机（顺序与通用写一致）。 */
    public void lockOpportunityForFinance(Long opportunityId) {
        lockOpportunityForFinance(opportunityId, false);
    }

    /** 财务写（草稿开票等可放宽到未签合同的场景传 allowDraft=true）。 */
    public void lockOpportunityForFinance(Long opportunityId, boolean allowDraft) {
        requireOpportunityForFinance(opportunityId, allowDraft);
        lock("channel_opportunity", opportunityId);
    }

    /** 交付操作允许项目负责人处理，业务锁仍按商机、合同、项目的顺序获取。 */
    public void lockProjectForDelivery(Long projectId) {
        // P1#5：租户口径统一 tenantScope（单租户下含历史 0 租户），与商机/写守卫一致
        String query = "SELECT id, opportunity_id, own_contract_id, owner_user_id FROM channel_project"
                + " WHERE id=? AND " + ChannelTenantContext.tenantScope("channel_project") + " AND deleted=0";
        var projects = jdbcTemplate.queryForList(query, projectId);
        if (projects.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Number opportunity = (Number) projects.getFirst().get("opportunity_id");
        if (opportunity != null) {
            lock("channel_opportunity", opportunity.longValue());
        }
        Number contract = (Number) projects.getFirst().get("own_contract_id");
        if (contract != null) {
            lock("channel_contract", contract.longValue());
        }
        var current = jdbcTemplate.queryForList(query + " FOR UPDATE", projectId);
        if (current.isEmpty() || !Objects.equals(opportunity, current.getFirst().get("opportunity_id"))
                || !Objects.equals(contract, current.getFirst().get("own_contract_id"))) {
            throw exception(INVALID_REFERENCE);
        }
        Number owner = (Number) current.getFirst().get("owner_user_id");
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null || owner != null && owner.longValue() == actor) {
            return;
        }
        // 三期：被指派了本项目交付事项的实施 / 研发，也要能推进交付（他们没有商机写权限）
        Long assigned = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_delivery_item"
                        + " WHERE project_id=? AND " + ChannelTenantContext.tenantScope("channel_delivery_item")
                        + " AND deleted=b'0' AND assignee_user_id=?",
                Long.class, projectId, actor);
        if (assigned != null && assigned > 0) {
            return;
        }
        if (opportunity != null) {
            requireOpportunity(opportunity.longValue(), true);
        } else {
            var departmentScope = scope(actor);
            if (departmentScope == null || !Boolean.TRUE.equals(departmentScope.getAll())) {
                throw exception(BUSINESS_ACCESS_DENIED);
            }
        }
    }

    /**
     * 三期：能看这条商机 —— 有正常可见范围，或者在这条商机下被指派了交付事项。
     * 现场实施/研发没有商机写权限，但需要能记现场反馈。
     */
    public void requireOpportunityOrAssignee(Long opportunityId) {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null) {
            return;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_delivery_item di WHERE di.opportunity_id=? AND "
                        + ChannelTenantContext.tenantScope("di")
                        + " AND di.deleted=0 AND di.assignee_user_id=?",
                Integer.class, opportunityId, actor);
        if (count != null && count > 0) {
            return;
        }
        requireOpportunity(opportunityId, false);
    }

    /**
     * 四期（P-6）：要动这条商机数据的场景用这个。
     *
     * <p>与 {@link #requireOpportunityOrAssignee} 的区别只在最后那一档：
     * 那边退回「只读可见」，用于纯记录性质的补充（如现场反馈）；
     * 这边退回「写权限」，避免只读用户去改账号、静默提醒、递增 lock_version 让负责人乐观锁失效。
     */
    public void requireOpportunityWritableOrAssignee(Long opportunityId) {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null) {
            return;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_delivery_item di WHERE di.opportunity_id=? AND "
                        + ChannelTenantContext.tenantScope("di")
                        + " AND di.deleted=0 AND di.assignee_user_id=?",
                Integer.class, opportunityId, actor);
        if (count != null && count > 0) {
            return;
        }
        requireOpportunity(opportunityId, true);
    }

    /**
     * 三期：里程碑所属项目的被指派人也能提交验收。
     *
     * <p>注意这里<b>不做</b>商机写权限校验：实施/PM 有 {@code acceptance:confirm} 就够了，
     * 他们不是商机负责人、也不是 write 协作成员，用 lockOpportunity 会被误拦。
     */
    public void requireMilestoneOrAssignee(Long milestoneId) {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null) {
            return;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_acceptance a"
                        + " JOIN channel_delivery_item di ON di.project_id=a.project_id AND di.tenant_id=a.tenant_id"
                        + " WHERE a.id=? AND " + ChannelTenantContext.tenantScope("a")
                        + " AND a.deleted=0 AND di.deleted=0 AND di.assignee_user_id=?",
                Integer.class, milestoneId, actor);
        if (count != null && count > 0) {
            return;
        }
        // 没有交付事项的被指派人：退回按正常可见范围判断
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_acceptance WHERE id=? AND "
                        + ChannelTenantContext.tenantScope("channel_acceptance") + " AND deleted=0",
                Integer.class, milestoneId);
        if (exists == null || exists == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public Long preferredRoleUser(String roleCode) {
        return jdbcTemplate.queryForList("SELECT u.id FROM system_users u"
                        + " JOIN system_user_role ur ON ur.user_id=u.id AND ur.tenant_id=u.tenant_id AND ur.deleted=0"
                        + " JOIN system_role r ON r.id=ur.role_id AND r.tenant_id=u.tenant_id AND r.deleted=0"
                        + " WHERE u.tenant_id=? AND u.deleted=0 AND u.status=0 AND r.status=0 AND r.code=?"
                        + " ORDER BY u.id LIMIT 1", Long.class, ChannelTenantContext.tenantId(), roleCode)
                .stream().findFirst().orElse(null);
    }

    public void lock(String table, Long id) {
        if (!TABLES.contains(table)) {
            throw new IllegalArgumentException("Unsupported business table");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Business locks require a transaction");
        }
        // F-03：单租户下历史 0 租户数据也要能锁到（与关系判定/requireOpportunity 同租户口径）
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM " + table
                + " WHERE id=? AND " + ChannelTenantContext.tenantScope(table) + " AND deleted=b'0' FOR UPDATE",
                Long.class, id);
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

    public BigDecimal deducted(Long planId) {
        return jdbcTemplate.queryForList("SELECT amount FROM channel_receivable_deduction WHERE receivable_plan_id=?"
                        + " AND tenant_id=? AND deleted=0 AND status='approved' FOR UPDATE",
                BigDecimal.class, planId, ChannelTenantContext.tenantId())
                .stream().reduce(BigDecimal.ZERO, BigDecimal::add);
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

    /**
     * 商机资金池口径（四期 B-9 统一入口，原来只写在 ChannelPayableService）。
     *
     * <p>= 该商机已确认到账、且核销到「有效合同的有效期次」上的核销额合计。
     * 应付确认付款与核销冲销都按这个口径判断「够不够扣」。
     */
    public BigDecimal availableCash(Long opportunityId) {
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a"
                        + " JOIN channel_receipt r ON r.id=a.receipt_id AND r.tenant_id=a.tenant_id"
                        + " JOIN channel_receivable_plan p ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " WHERE r.opportunity_id=? AND r.tenant_id=? AND a.deleted=0 AND a.status='active'"
                        + " AND r.deleted=0 AND r.status='confirmed' AND p.deleted=0 AND p.status='active'"
                        + " AND c.deleted=0 AND c.opportunity_id=r.opportunity_id",
                BigDecimal.class, opportunityId, ChannelTenantContext.tenantId());
    }

    /** 该商机已确认付款（已付）的应付合计，用于从资金池里扣掉已支出的部分。 */
    public BigDecimal paidPayable(Long opportunityId) {
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_payable"
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status='paid'",
                BigDecimal.class, opportunityId, ChannelTenantContext.tenantId());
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
            jdbcTemplate.update("UPDATE channel_receivable_collection SET promise_status='fulfilled',updater=?"
                            + " WHERE receivable_plan_id=? AND tenant_id=? AND deleted=0 AND promise_status IN ('open','broken')",
                    actor().toString(), planId, ChannelTenantContext.tenantId());
            jdbcTemplate.update("UPDATE channel_task SET status='completed',completed_by=?,completed_time=?,result=?,lock_version=lock_version+1"
                            + " WHERE tenant_id=? AND opportunity_id=? AND kind='contract_promise_due' AND deleted=0"
                            + " AND status IN ('pending','processing') AND target_id IN (SELECT id FROM channel_receivable_collection"
                            + " WHERE receivable_plan_id=? AND tenant_id=? AND deleted=0)",
                    actor(), LocalDateTime.now(), "应收已全部核销", ChannelTenantContext.tenantId(), opportunityId, planId,
                    ChannelTenantContext.tenantId());
            jdbcTemplate.update("UPDATE channel_task SET status='completed', completed_by=?, completed_time=?, result=?"
                    + ", lock_version=lock_version+1 WHERE tenant_id=? AND opportunity_id=? AND target_id=?"
                    + " AND target_type='receivable_plan' AND kind IN ('overdue_receivable','receivable_due_soon') AND deleted=b'0'"
                    + " AND status IN ('pending','processing')", actor(), LocalDateTime.now(), "应收已全部核销",
                    ChannelTenantContext.tenantId(), opportunityId, planId);
        } else {
            jdbcTemplate.update("UPDATE channel_receivable_collection SET promise_status='open',updater=?"
                            + " WHERE receivable_plan_id=? AND tenant_id=? AND deleted=0 AND promise_status='fulfilled'",
                    actor().toString(), planId, ChannelTenantContext.tenantId());
            jdbcTemplate.update("UPDATE channel_task SET status='pending', completed_by=NULL, completed_time=NULL, result=NULL"
                    + ", lock_version=lock_version+1 WHERE tenant_id=? AND opportunity_id=? AND target_id=?"
                    + " AND target_type='receivable_plan' AND kind IN ('overdue_receivable','receivable_due_soon') AND deleted=b'0'"
                    + " AND status='completed' AND result='应收已全部核销'", ChannelTenantContext.tenantId(), opportunityId, planId);
        }
    }
}
