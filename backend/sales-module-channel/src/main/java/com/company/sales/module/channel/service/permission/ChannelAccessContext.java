package com.company.sales.module.channel.service.permission;

import com.company.sales.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 项目级访问上下文（三期 §2.2）：判定当前用户对某一条商机/项目的有效关系。
 *
 * <p><b>为什么需要它</b>：一人多职时，同一个人的「账号级能力」是全并集的，
 * 但「这一单」他不一定有商务身份——比如商务兼实施，同事老李只派了交付任务给他，
 * 他就该看得到交付事项，却绝不能看到老李这单的客户预算、报价与合同额。
 * 所以脱敏必须按<b>单条关系</b>判，而不是只看账号能力。
 *
 * <p>三种关系：
 * <ul>
 *   <li>{@link Relation#COMMERCIAL} 商务/管理：总控、本人主责、部门管理范围内、或商机协作成员；</li>
 *   <li>{@link Relation#FINANCE} 财务核账：有财务经办能力，且该单已进入合同/财务阶段；</li>
 *   <li>{@link Relation#DELIVERY_ONLY} 纯交付协助：以上都不满足（只被派了交付任务或挂项目交付）。</li>
 * </ul>
 */
@Component
public class ChannelAccessContext {

    /** 一条商机上的有效关系 */
    public enum Relation {
        /** 商务 / 管理关系：可以看售前与渠道机密 */
        COMMERCIAL,
        /** 财务核账关系：可以看合同与回款，但不看售前报价 */
        FINANCE,
        /** 纯交付协助：只能看交付骨架，金额与客户商务信息一律脱敏 */
        DELIVERY_ONLY
    }

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /**
     * 判定当前用户在某商机上的有效关系。
     *
     * @param opportunityId 商机编号
     * @param userId        当前用户
     * @return 关系类型，取最高的一档
     */
    public Relation relation(Long opportunityId, Long userId) {
        if (opportunityId == null || userId == null) {
            return Relation.DELIVERY_ONLY;
        }
        // P2：请求内缓存——同一请求里同一商机只算一次关系（看板/列表/名称解析都受益）。
        // 注意：若同一请求内先读后写改变了这一单的关系（极少，写多为独立事务），缓存可能短暂偏旧；
        // 写操作后需要最新关系的场景应走新请求或绕过缓存。
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        String cacheKey = ChannelAccessContext.class.getName() + ".rel." + userId + ":" + opportunityId;
        if (attrs != null) {
            Object cached = attrs.getAttribute(cacheKey, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof Relation relation) {
                return relation;
            }
        }
        Relation computed = computeRelation(opportunityId, userId);
        if (attrs != null) {
            attrs.setAttribute(cacheKey, computed, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        }
        return computed;
    }

    private Relation computeRelation(Long opportunityId, Long userId) {
        // 1) 总控：全部数据（按传入 userId 判，绝不读请求级登录态——后台定时任务也要判准）
        if (businessGuard.hasPermission(userId, "channel:finance:secret")) {
            return Relation.COMMERCIAL;
        }
        // 2) 商务关系：本人主责 / 读或写协作成员 / 本人是主渠道负责人
        //    F-13：read 协作者也算商务（能看），但不能「可写」——写的能力由 canWrite* 另行判定。
        String commercial = "SELECT COUNT(*) FROM channel_opportunity op WHERE op.id=? AND "
                + ChannelTenantContext.tenantScope("op") + " AND op.deleted=b'0'"
                + " AND (op.owner_user_id=?"
                + " OR EXISTS (SELECT 1 FROM channel_opportunity_member m WHERE m.opportunity_id=op.id"
                + "   AND m.tenant_id=op.tenant_id AND m.deleted=b'0' AND m.user_id=?"
                + "   AND m.access_level IN ('read','write')))";
        if (count(commercial, opportunityId, userId, userId) > 0) {
            return Relation.COMMERCIAL;
        }
        // 3) 商务主管：部门范围。与写守卫 ChannelBusinessGuard.visibility(write) 逐分支同源——
        //    scope.getAll() 放全部；scope.getDeptIds().contains(op.owner_dept_id) 放本部门（框架已按
        //    data_scope 1/2/3/4/5 展开成 deptIds，DEPT_AND_CHILD 的下级也在里面）。
        if (deptScopeCovers(opportunityId, userId)) {
            return Relation.COMMERCIAL;
        }
        // 4) 财务关系：具备「财务经办能力」（只有财务持有的码，能力并集，不排除兼商务）且该单已进入合同/财务阶段。
        //    到这里说明前面商务分支都没命中（非 COMMERCIAL），所以「财务+商务兼职」在同事已签单上会正确落到 FINANCE；
        //    纯商务（即便持 finance:contract）达不到这里（会落 DELIVERY_ONLY），不会被当成财务。
        if (businessGuard.hasFinanceCapability(userId) && financeReachable(opportunityId)) {
            return Relation.FINANCE;
        }
        return Relation.DELIVERY_ONLY;
    }

    /**
     * 当前用户是否对该商机具备「商务可写」关系（F-13）。
     *
     * <p>写守卫（{@code ChannelBusinessGuard.lockOpportunity}）只认「本人主责 / write 协作成员 /
     * 部门管理范围 / 总控」。read 协作者即便被判为 {@link Relation#COMMERCIAL}（只读可见），
     * 这里也必须返回 false，避免前端亮着按钮、点下去 403。
     */
    public boolean canWriteCommercial(Long opportunityId, Long userId) {
        if (opportunityId == null || userId == null) {
            return false;
        }
        // P2：请求内缓存（与 relation 同生命周期）
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        String cacheKey = ChannelAccessContext.class.getName() + ".write." + userId + ":" + opportunityId;
        if (attrs != null) {
            Object cached = attrs.getAttribute(cacheKey, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof Boolean writable) {
                return writable;
            }
        }
        boolean computed = computeCanWriteCommercial(opportunityId, userId);
        if (attrs != null) {
            attrs.setAttribute(cacheKey, computed, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        }
        return computed;
    }

    private boolean computeCanWriteCommercial(Long opportunityId, Long userId) {
        if (businessGuard.hasPermission(userId, "channel:finance:secret")) {
            return true;
        }
        String writable = "SELECT COUNT(*) FROM channel_opportunity op WHERE op.id=? AND "
                + ChannelTenantContext.tenantScope("op") + " AND op.deleted=b'0'"
                + " AND (op.owner_user_id=?"
                + " OR EXISTS (SELECT 1 FROM channel_opportunity_member m WHERE m.opportunity_id=op.id"
                + "   AND m.tenant_id=op.tenant_id AND m.deleted=b'0' AND m.user_id=?"
                + "   AND m.access_level='write'))";
        if (count(writable, opportunityId, userId, userId) > 0) {
            return true;
        }
        // 与写守卫一致：仅「全公司」或「本部门（elescope.deptIds 含 op.owner_dept_id）」可写
        return deptScopeCovers(opportunityId, userId);
    }

    /**
     * 当前用户是否可对「这一单」做财务写操作（开票/到账/核销/应付/处理财务指令，P1#4）。
     *
     * <p>与 {@link #financeWriteVisibility} 同口径：具备财务经办能力 + 存在 signed/terminated 本方合同
     * 或 pending 财务指令。下发到前端作「登记到账」等财务写按钮的行级许可位，
     * 不再用 {@code relation==='FINANCE'} 糊弄（只有草稿合同时必须为 false）。
     */
    public boolean canWriteFinance(Long opportunityId, Long userId) {
        if (opportunityId == null || userId == null) {
            return false;
        }
        if (!businessGuard.hasFinanceCapability(userId)) {
            return false;
        }
        // 导出预热命中则直接用，避免逐行再查（key 与 prefetchForExport 写入的一致）
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            Object cached = attrs.getAttribute(finWriteCacheKey(userId, opportunityId),
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof Boolean writable) {
                return writable;
            }
        }
        // 与 requireOpportunityForFinance 共用 financeWriteVisibility 同一段 SQL（含 creator≠本人 防自升级）
        String sql = "SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE channel_scope_op.id=?"
                + " AND " + ChannelTenantContext.tenantScope("channel_scope_op") + " AND channel_scope_op.deleted=b'0'"
                + " AND (" + financeWriteVisibility("channel_scope_op", userId) + ")";
        Integer hit = jdbcTemplate.queryForObject(sql, Integer.class, opportunityId);
        return hit != null && hit > 0;
    }

    /**
     * 当前用户「可做财务写操作」的商机 id 全集（P2：看板批量算，消除逐行 N+1）。
     *
     * <p>与 {@link #canWriteFinance} 同一段 SQL（financeWriteVisibility），一次查出本租户下命中的所有商机 id，
     * 请求内缓存。非财务能力者返回空集。
     */
    public java.util.Set<Long> financeWritableOpportunityIds() {
        Long current = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        if (current == null) {
            return java.util.Set.of();
        }
        return financeWritableOpportunityIds(current);
    }

    /** 指定用户的可财务写商机全集（后台任务无登录态时按人判定）。 */
    public java.util.Set<Long> financeWritableOpportunityIds(Long userId) {
        if (userId == null) {
            return java.util.Set.of();
        }
        if (!businessGuard.hasFinanceCapability(userId)) {
            return java.util.Set.of();
        }
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        String key = ChannelAccessContext.class.getName() + ".finWriteSet." + userId;
        if (attrs != null) {
            Object cached = attrs.getAttribute(key, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof java.util.Set<?> set) {
                @SuppressWarnings("unchecked") java.util.Set<Long> typed = (java.util.Set<Long>) set;
                return typed;
            }
        }
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT channel_scope_op.id FROM channel_opportunity channel_scope_op WHERE "
                        + ChannelTenantContext.tenantScope("channel_scope_op") + " AND channel_scope_op.deleted=b'0' AND ("
                        + financeWriteVisibility("channel_scope_op", userId) + ")", Long.class);
        java.util.Set<Long> result = new java.util.HashSet<>(ids);
        if (attrs != null) {
            attrs.setAttribute(key, result, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        }
        return result;
    }

    /**
     * 导出批量预热：对一批商机一次性算出 relation / canWriteCommercial / canWriteFinance，
     * 写入与 {@link #relation} / {@link #canWriteCommercial} / {@link #canWriteFinance} 相同的请求级缓存键。
     * 之后逐行调 {@code maskFor} 时全部命中缓存，不再逐行 N+1 查询。
     *
     * <p>隐藏约束：只有在有 Web 请求上下文（RequestAttributes 非空）时才预热缓存；无请求上下文（如异步 / 任务）
     * 直接不预热，退回原逐行计算，行为不变。
     */
    public void prefetchForExport(java.util.Collection<Long> opportunityIds) {
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            return;
        }
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            return;
        }
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return;
        }
        List<Long> ids = opportunityIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        boolean boss = businessGuard.hasPermission(userId, "channel:finance:secret");
        boolean deptAll = false;
        java.util.Set<Long> deptIds = java.util.Set.of();
        DeptDataPermissionRespDTO scope = dataScope(userId);
        if (scope != null) {
            deptAll = Boolean.TRUE.equals(scope.getAll());
            deptIds = scope.getDeptIds() == null ? java.util.Set.of() : new HashSet<>(scope.getDeptIds());
        }
        String in = placeholders(ids.size());

        // 1) 商务可读（owner / read|write 成员）——一次查回命中的商机 id
        List<Object> commercialArgs = new java.util.ArrayList<>();
        commercialArgs.add(userId);
        commercialArgs.add(userId);
        commercialArgs.addAll(ids);
        java.util.Set<Long> commercialIds = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT op.id FROM channel_opportunity op WHERE " + ChannelTenantContext.tenantScope("op")
                        + " AND op.deleted=b'0' AND (op.owner_user_id=?"
                        + " OR EXISTS (SELECT 1 FROM channel_opportunity_member m WHERE m.opportunity_id=op.id"
                        + "   AND m.tenant_id=op.tenant_id AND m.deleted=b'0' AND m.user_id=?"
                        + "   AND m.access_level IN ('read','write')))"
                        + " AND op.id IN (" + in + ")", Long.class, commercialArgs.toArray()));

        // 2) 商务可写（owner / write 成员）——一次查回命中的商机 id
        List<Object> writeArgs = new java.util.ArrayList<>();
        writeArgs.add(userId);
        writeArgs.add(userId);
        writeArgs.addAll(ids);
        java.util.Set<Long> writeIds = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT op.id FROM channel_opportunity op WHERE " + ChannelTenantContext.tenantScope("op")
                        + " AND op.deleted=b'0' AND (op.owner_user_id=?"
                        + " OR EXISTS (SELECT 1 FROM channel_opportunity_member m WHERE m.opportunity_id=op.id"
                        + "   AND m.tenant_id=op.tenant_id AND m.deleted=b'0' AND m.user_id=?"
                        + "   AND m.access_level='write'))"
                        + " AND op.id IN (" + in + ")", Long.class, writeArgs.toArray()));

        // 3) owner_dept_id（供 deptScopeCovers 判断，避免逐行查）
        java.util.Map<Long, Long> deptOf = new java.util.HashMap<>();
        List<Object> deptArgs = new java.util.ArrayList<>(ids);
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, owner_dept_id FROM channel_opportunity WHERE " + ChannelTenantContext.tenantScope("channel_opportunity")
                        + " AND deleted=b'0' AND id IN (" + in + ")", deptArgs.toArray())) {
            deptOf.put(((Number) row.get("id")).longValue(),
                    row.get("owner_dept_id") == null ? null : ((Number) row.get("owner_dept_id")).longValue());
        }

        // 4) 财务可写集合（复用既有批量 SQL）
        java.util.Set<Long> financeWriteIds = businessGuard.hasFinanceCapability(userId)
                ? financeWritableOpportunityIds(userId) : java.util.Set.of();
        // 5) 财务可见起点（有合同/开票/回款/应付/指令）——一次查回命中的商机 id
        java.util.Set<Long> reachIds = new HashSet<>();
        String reachSql = "SELECT DISTINCT op.id FROM channel_opportunity op WHERE " + ChannelTenantContext.tenantScope("op")
                + " AND op.deleted=b'0' AND ("
                + " EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND " + ChannelTenantContext.tenantScope("c") + " AND c.deleted=0 AND c.kind='own' AND c.status IN ('draft','pending_sign','signed','terminated'))"
                + " OR EXISTS (SELECT 1 FROM channel_finance_instruction fi WHERE fi.opportunity_id=op.id AND " + ChannelTenantContext.tenantScope("fi") + " AND fi.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_invoice inv WHERE inv.opportunity_id=op.id AND " + ChannelTenantContext.tenantScope("inv") + " AND inv.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_receipt r WHERE r.opportunity_id=op.id AND " + ChannelTenantContext.tenantScope("r") + " AND r.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_payable p WHERE p.opportunity_id=op.id AND " + ChannelTenantContext.tenantScope("p") + " AND p.deleted=0)"
                + " ) AND op.id IN (" + in + ")";
        reachIds.addAll(jdbcTemplate.queryForList(reachSql, Long.class, withInArgs(ids)));

        for (Long id : ids) {
            boolean deptCovered = deptAll
                    || (deptOf.get(id) != null && deptIds.contains(deptOf.get(id)));
            // relation：总控/商务可读/部门范围 → COMMERCIAL；否则财务可达 → FINANCE；否则 DELIVERY_ONLY
            Relation relation;
            if (boss || commercialIds.contains(id) || deptCovered) {
                relation = Relation.COMMERCIAL;
            } else if (businessGuard.hasFinanceCapability(userId) && reachIds.contains(id)) {
                relation = Relation.FINANCE;
            } else {
                relation = Relation.DELIVERY_ONLY;
            }
            attrs.setAttribute(relCacheKey(userId, id), relation,
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            boolean writable = boss || writeIds.contains(id) || deptCovered;
            attrs.setAttribute(writeCacheKey(userId, id), writable,
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            attrs.setAttribute(finWriteCacheKey(userId, id), financeWriteIds.contains(id),
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        }
    }

    private static String relCacheKey(Long userId, Long opportunityId) {
        return ChannelAccessContext.class.getName() + ".rel." + userId + ":" + opportunityId;
    }

    private static String writeCacheKey(Long userId, Long opportunityId) {
        return ChannelAccessContext.class.getName() + ".write." + userId + ":" + opportunityId;
    }

    /** canWriteFinance 走 SQL 计算不是缓存键，这里给导出预热单独存一份（maskFor 里会先查它）。 */
    private static String finWriteCacheKey(Long userId, Long opportunityId) {
        return ChannelAccessContext.class.getName() + ".finWrite." + userId + ":" + opportunityId;
    }

    private static String placeholders(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(i == 0 ? "?" : ",?");
        }
        return sb.toString();
    }

    private static Object[] withInArgs(List<Long> ids) {
        return ids.toArray();
    }

    /**
     * 财务可见起点（三期 §2.1 第 2 条）：该商机已进入合同草稿/待签/已签、
     * 或有开票 / 回款 / 应付 / 财务指令记录。
     */
    public boolean financeReachable(Long opportunityId) {
        // P2：租户口径统一走 tenantScope（单租户下含历史 0 租户），与关系/写守卫一致。
        String sql = "SELECT ("
                + " EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=? AND "
                + ChannelTenantContext.tenantScope("c") + " AND c.deleted=0"
                + "   AND c.kind='own' AND c.status IN ('draft','pending_sign','signed','terminated'))"
                + " OR EXISTS (SELECT 1 FROM channel_finance_instruction fi WHERE fi.opportunity_id=? AND "
                + ChannelTenantContext.tenantScope("fi") + " AND fi.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_invoice inv WHERE inv.opportunity_id=? AND "
                + ChannelTenantContext.tenantScope("inv") + " AND inv.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_receipt r WHERE r.opportunity_id=? AND "
                + ChannelTenantContext.tenantScope("r") + " AND r.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_payable p WHERE p.opportunity_id=? AND "
                + ChannelTenantContext.tenantScope("p") + " AND p.deleted=0)"
                + " ) AS hit";
        Integer hit = jdbcTemplate.queryForObject(sql, Integer.class,
                opportunityId, opportunityId, opportunityId, opportunityId, opportunityId);
        return hit != null && hit > 0;
    }

    /**
     * 财务写作范围（拼进「纯财务锁商机」的 OR 分支，F-05）。
     *
     * <p>纯财务做财务写操作（开票/到账/核销/应付/处理财务指令）的放行口径比读起点窄：
     * 只认「已签/已终止本方合同，或存在待处理（pending）的财务指令」，且 pending 分支要求
     * {@code creator <> 当前用户}（防自升级）。<b>不放开</b> draft/pending_sign，也不放开只开票/
     * 到账但没合同的单。租户口径与关系判定一致（{@link ChannelTenantContext#tenantScope}）。
     *
     * <p>仅供 {@link ChannelBusinessGuard#lockOpportunityForFinance} 使用；通用 {@code visibility(write)}
     * 不含财务分支（避免商务写操作被误放行到售前单 / 财务单）。
     *
     * @param userId 当前用户；非空时，pending 指令分支要求 {@code creator <> userId}——
     *               防止本人先自建一条 pending 指令就把自己「升级」到可写财务（最小自升级防护）。
     *               null（系统/无上下文）时不做此限制。
     */
    public String financeWriteVisibility(String alias, Long userId) {
        String creatorGuard = userId == null ? ""
                : " AND COALESCE(channel_scope_fi.creator,'') <> '" + userId + "'";
        return "EXISTS (SELECT 1 FROM channel_contract channel_scope_c WHERE channel_scope_c.opportunity_id=" + alias + ".id"
                + " AND " + ChannelTenantContext.tenantScope("channel_scope_c") + " AND channel_scope_c.deleted=0"
                + " AND channel_scope_c.kind='own'"
                + " AND channel_scope_c.status IN ('signed','terminated'))"
                + " OR EXISTS (SELECT 1 FROM channel_finance_instruction channel_scope_fi"
                + " WHERE channel_scope_fi.opportunity_id=" + alias + ".id"
                + " AND " + ChannelTenantContext.tenantScope("channel_scope_fi") + " AND channel_scope_fi.deleted=0"
                + " AND channel_scope_fi.status='pending'" + creatorGuard + ")";
    }

    /**
     * 财务行级可见范围（拼进 visibility 的 OR 分支）。
     *
     * @param alias 商机表别名
     * @param updateTarget 若该 SQL 正 UPDATE/DELETE 财务本表（receipt/invoice/payable/finance_instruction），
     *                     传 true：MySQL 不允许 UPDATE 子查询 FROM 直接引用被更新的表，改用派生表包一层；
     *                     只读查询传 false：普通 EXISTS，EXPLAIN 更简单、可走索引。
     */
    public String financeVisibility(String alias, boolean updateTarget) {
        return "EXISTS (SELECT 1 FROM channel_contract channel_scope_c WHERE channel_scope_c.opportunity_id=" + alias + ".id"
                + " AND " + ChannelTenantContext.tenantScope("channel_scope_c") + " AND channel_scope_c.deleted=0"
                + " AND channel_scope_c.kind='own'"
                + " AND channel_scope_c.status IN ('draft','pending_sign','signed','terminated'))"
                + fiSub("channel_finance_instruction", alias, updateTarget)
                + fiSub("channel_invoice", alias, updateTarget)
                + fiSub("channel_receipt", alias, updateTarget)
                + fiSub("channel_payable", alias, updateTarget);
    }

    /** 兼容只读默认：大多数调用（列表/详情读）走普通 EXISTS。 */
    public String financeVisibility(String alias) {
        return financeVisibility(alias, false);
    }

    /**
     * 财务单据「存在即已进入财务阶段」分支。
     *
     * @param updateTarget 更新财务本表时为 true，用派生表规避 MySQL 1093（Self-update in FROM）；
     *                     只读查询为 false，普通 EXISTS 可走 {table}(tenant_id,deleted,opportunity_id) 索引。
     */
    private static String fiSub(String table, String alias, boolean updateTarget) {
        String scope = "channel_scope_" + table;
        String inner = "SELECT opportunity_id, tenant_id, deleted FROM " + table
                + " WHERE " + ChannelTenantContext.tenantScope(table) + " AND deleted=0";
        String from = updateTarget ? "(" + inner + " LIMIT 18446744073709551615) " + scope : table + " " + scope;
        return " OR EXISTS (SELECT 1 FROM " + from
                + " WHERE " + scope + ".opportunity_id=" + alias + ".id AND " + ChannelTenantContext.tenantScope(scope)
                + " AND " + scope + ".deleted=0)";
    }



    /**
     * 当前用户的数据权限范围是否覆盖该商机（F-03，与写守卫 {@code visibility(write)} 逐分支同源）。
     *
     * <p>只认两种：{@code scope.getAll()==true}（全公司），或 {@code scope.getDeptIds()} 含该商机
     * 负责人的 {@code owner_dept_id}。框架的 {@code getDeptDataPermission} 已按 data_scope
     * 1/2/3/4/5 把「本部门 / 部门及以下 / 自定义部门」统一展开成 deptIds，因此这里不再自造向下展开。
     *
     * <p>商机 tenant（线上常为 0）与用户 tenant（常为 1）可能不同，按 op.id 取 owner_dept_id，
     * 不比较租户，避免单租户模式下 0/1 错配把主管降级。
     */
    private boolean deptScopeCovers(Long opportunityId, Long userId) {
        DeptDataPermissionRespDTO scope = dataScope(userId);
        if (scope == null) {
            return false;
        }
        if (Boolean.TRUE.equals(scope.getAll())) {
            return true;
        }
        if (scope.getDeptIds() == null || scope.getDeptIds().isEmpty()) {
            return false;
        }
        List<Long> ownerDept = jdbcTemplate.queryForList(
                "SELECT owner_dept_id FROM channel_opportunity WHERE id=? AND "
                        + ChannelTenantContext.tenantScope("channel_opportunity") + " AND deleted=b'0'",
                Long.class, opportunityId);
        return !ownerDept.isEmpty() && ownerDept.get(0) != null && scope.getDeptIds().contains(ownerDept.get(0));
    }

    /**
     * 数据权限范围：直接复用 {@link ChannelBusinessGuard#dataScope}（其内部已做请求内缓存），
     * 不再在关系层重复缓存，避免两份缓存生命周期不一致。
     */
    private DeptDataPermissionRespDTO dataScope(Long userId) {
        return businessGuard.dataScope(userId);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
