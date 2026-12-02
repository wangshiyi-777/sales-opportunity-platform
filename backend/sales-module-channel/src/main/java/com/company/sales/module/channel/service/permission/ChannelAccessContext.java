package com.company.sales.module.channel.service.permission;

import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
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
        // 1) 总控：全部数据
        if (businessGuard.hasPermission("channel:finance:secret")) {
            return Relation.COMMERCIAL;
        }
        Long tenant = ChannelTenantContext.tenantId();
        // 2) 商务关系：本人主责 / 部门管理范围 / 商机协作成员 / 本人是主渠道负责人
        String commercial = "SELECT COUNT(*) FROM channel_opportunity op WHERE op.id=? AND op.tenant_id=? AND op.deleted=b'0'"
                + " AND (op.owner_user_id=?"
                + " OR EXISTS (SELECT 1 FROM channel_opportunity_member m WHERE m.opportunity_id=op.id"
                + "   AND m.tenant_id=op.tenant_id AND m.deleted=b'0' AND m.user_id=?"
                + "   AND m.access_level IN ('read','write')))";
        if (count(commercial, opportunityId, tenant, userId, userId) > 0) {
            return Relation.COMMERCIAL;
        }
        // 3) 商务主管：部门及以下（沿用框架的数据权限范围）
        if (businessGuard.hasPermission("channel:finance:presales") && inDeptScope(opportunityId, userId)) {
            return Relation.COMMERCIAL;
        }
        // 4) 财务关系：有经办能力，且该单已进入合同/财务阶段
        if (businessGuard.hasPermission("channel:finance:contract") && financeReachable(opportunityId)) {
            return Relation.FINANCE;
        }
        return Relation.DELIVERY_ONLY;
    }

    /**
     * 财务可见起点（三期 §2.1 第 2 条）：该商机已进入合同草稿/待签/已签、
     * 或有开票 / 回款 / 应付 / 财务指令记录。
     */
    public boolean financeReachable(Long opportunityId) {
        Long tenant = ChannelTenantContext.tenantId();
        String sql = "SELECT ("
                + " EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=? AND c.tenant_id=? AND c.deleted=0"
                + "   AND c.kind='own' AND c.status IN ('draft','pending_sign','signed','terminated'))"
                + " OR EXISTS (SELECT 1 FROM channel_finance_instruction fi WHERE fi.opportunity_id=? AND fi.tenant_id=? AND fi.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_invoice inv WHERE inv.opportunity_id=? AND inv.tenant_id=? AND inv.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_receipt r WHERE r.opportunity_id=? AND r.tenant_id=? AND r.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_payable p WHERE p.opportunity_id=? AND p.tenant_id=? AND p.deleted=0)"
                + " ) AS hit";
        Integer hit = jdbcTemplate.queryForObject(sql, Integer.class,
                opportunityId, tenant, opportunityId, tenant, opportunityId, tenant,
                opportunityId, tenant, opportunityId, tenant);
        return hit != null && hit > 0;
    }

    /**
     * 财务行级可见范围（拼进 visibility 的 OR 分支）。
     */
    public String financeVisibility(String alias) {
        Long tenant = ChannelTenantContext.tenantId();
        return "EXISTS (SELECT 1 FROM channel_contract channel_scope_c WHERE channel_scope_c.opportunity_id=" + alias + ".id"
                + " AND channel_scope_c.tenant_id=" + tenant + " AND channel_scope_c.deleted=0"
                + " AND channel_scope_c.kind='own'"
                + " AND channel_scope_c.status IN ('draft','pending_sign','signed','terminated'))"
                + " OR EXISTS (SELECT 1 FROM channel_finance_instruction channel_scope_fi"
                + " WHERE channel_scope_fi.opportunity_id=" + alias + ".id"
                + " AND channel_scope_fi.tenant_id=" + tenant + " AND channel_scope_fi.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_invoice channel_scope_inv"
                + " WHERE channel_scope_inv.opportunity_id=" + alias + ".id"
                + " AND channel_scope_inv.tenant_id=" + tenant + " AND channel_scope_inv.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_receipt channel_scope_rc"
                + " WHERE channel_scope_rc.opportunity_id=" + alias + ".id"
                + " AND channel_scope_rc.tenant_id=" + tenant + " AND channel_scope_rc.deleted=0)"
                + " OR EXISTS (SELECT 1 FROM channel_payable channel_scope_pay"
                + " WHERE channel_scope_pay.opportunity_id=" + alias + ".id"
                + " AND channel_scope_pay.tenant_id=" + tenant + " AND channel_scope_pay.deleted=0)";
    }

    /**
     * 是否属于该用户的数据权限部门范围（商务主管 data_scope = 4 用）。
     *
     * <p>直接按「用户归属部门」判定，不依赖框架的数据权限解析：主管的数据权限就是
     * 本部门及以下，而 owner_dept_id 存的就是商机负责人的部门。
     */
    private boolean inDeptScope(Long opportunityId, Long userId) {
        // 四期（P-11）：
        //  ① 原来 system_users 没带租户条件，跨租户同 id 会误判；
        //  ② 原来只比较「部门相等」，主管看不到下级部门的人。
        // 做法：先取负责人的部门（带租户条件），再判断它是否在「主管部门及其下级」里。
        Long tenant = ChannelTenantContext.tenantId();
        List<Long> ownerDept = jdbcTemplate.queryForList(
                "SELECT owner.dept_id FROM channel_opportunity op"
                        + " JOIN system_users owner ON owner.id=op.owner_user_id AND owner.deleted=0"
                        + " AND owner.tenant_id=op.tenant_id"
                        + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=b'0'",
                Long.class, opportunityId, tenant);
        if (ownerDept.isEmpty() || ownerDept.get(0) == null) {
            return false;
        }
        Long deptId = ownerDept.get(0);
        // 主管部门及其所有下级：逐级向下展开（最多 8 层，足够覆盖实际组织架构）
        Set<Long> subtree = new HashSet<>();
        Set<Long> frontier = new HashSet<>();
        List<Long> myDept = jdbcTemplate.queryForList(
                "SELECT dept_id FROM system_users WHERE id=? AND deleted=0 AND tenant_id=?",
                Long.class, userId, tenant);
        if (myDept.isEmpty() || myDept.get(0) == null) {
            return false;
        }
        subtree.add(myDept.get(0));
        frontier.add(myDept.get(0));
        for (int level = 0; level < 8 && !frontier.isEmpty(); level++) {
            String in = frontier.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            List<Long> children = jdbcTemplate.queryForList(
                    "SELECT id FROM system_dept WHERE deleted=0 AND tenant_id=? AND parent_id IN (" + in + ")",
                    Long.class, tenant);
            frontier = new HashSet<>();
            for (Long child : children) {
                if (subtree.add(child)) {
                    frontier.add(child);
                }
            }
        }
        return subtree.contains(deptId);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
