package com.company.sales.module.channel.service.member;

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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 项目成员贡献度与差异化人工核算（二期 §2.4），零日报。
 *
 * <p>双轨采集：
 * <ul>
 *   <li>写代码的：Codeup 去重活跃提交天 × 立项快照系数 = 折算编码人天；</li>
 *   <li>不写代码的实施 / PM：累计关闭的交付事项确认人天（{@code actual_man_days}）。</li>
 * </ul>
 *
 * <p><b>可见性红线</b>：日成本与人工金额（元）只有总控（{@code channel:finance:secret}）能看到；
 * PM 只能看人天、关单数与占比；研发/实施看不到他人行。
 */
@Service
public class ChannelMemberShareService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /**
     * 汇总项目成员贡献（可反复调；结项冻结后按冻结值返回）。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> summarize(Long projectId) {
        businessGuard.requirePermission("channel:member-share:query");
        // 四期（P-5）：原来只按租户查项目，谁拿到项目编号都能看别人的成员产出（人天 / 成本）。
        requireProjectVisible(projectId);
        Map<String, Object> project = loadProject(projectId);
        boolean frozen = Boolean.TRUE.equals(project.get("frozen_project"));
        if (frozen) {
            return rows(projectId, true);
        }
        // 四期（P-5）：原来每次查询都在事务里重建写表，同时两个查询会互相覆盖。
        // 已有数据就直接返回；只有缺数据（首次查看 / 成员变动后为空）才重建。
        List<Map<String, Object>> existing = rows(projectId, false);
        if (!existing.isEmpty()) {
            return existing;
        }
        rebuild(projectId, project);
        return rows(projectId, false);
    }

    /**
     * 项目可见性：项目负责人本人、有研发查看权限、或关联商机在当前账号可见范围内。
     */
    private void requireProjectVisible(Long projectId) {
        Integer visible = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_project pr"
                        + " LEFT JOIN channel_opportunity op ON op.id=pr.opportunity_id AND op.tenant_id=pr.tenant_id"
                        + " AND op.deleted=0"
                        + " WHERE pr.id=? AND pr.tenant_id=? AND pr.deleted=0"
                        + " AND ("
                        + businessGuard.internalProjectVisibility("pr")
                        + " OR (op.id IS NOT NULL AND " + businessGuard.visibility("op", false) + "))",
                Integer.class, projectId, ChannelTenantContext.tenantId());
        if (visible == null || visible == 0) {
            throw exception(PROJECT_NOT_EXISTS);
        }
    }

    /** 核定某人投入人天（结项前可微调），并重算占比 */
    @Transactional(rollbackFor = Exception.class)
    public void settle(Long projectId, Long userId, BigDecimal settledManDays) {
        businessGuard.requirePermission("channel:member-share:settle");
        businessGuard.lockProjectForDelivery(projectId);
        Map<String, Object> project = loadProject(projectId);
        if (Boolean.TRUE.equals(project.get("frozen_project"))) {
            throw new ServiceException(INVALID_STATE.getCode(), "项目已结项并冻结贡献，不允许再改");
        }
        if (settledManDays != null && settledManDays.signum() < 0) {
            throw exception(INVALID_AMOUNT);
        }
        int updated = jdbcTemplate.update("UPDATE channel_project_member_share SET settled_man_days=?, updater=?"
                        + " WHERE tenant_id=? AND project_id=? AND user_id=? AND deleted=0",
                settledManDays, String.valueOf(businessGuard.actor()),
                ChannelTenantContext.tenantId(), projectId, userId);
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
        recalcPercent(projectId);
    }

    /** 结项冻结：写入日成本快照与个人人工成本，之后不再变 */
    @Transactional(rollbackFor = Exception.class)
    public void freeze(Long projectId) {
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.lockProjectForDelivery(projectId);
        String actor = String.valueOf(businessGuard.actor());
        List<Map<String, Object>> shares = jdbcTemplate.queryForList(
                "SELECT id, user_id, settled_man_days FROM channel_project_member_share"
                        + " WHERE tenant_id=? AND project_id=? AND deleted=0 AND frozen=b'0'",
                ChannelTenantContext.tenantId(), projectId);
        for (Map<String, Object> share : shares) {
            Long userId = ((Number) share.get("user_id")).longValue();
            BigDecimal manDays = (BigDecimal) share.get("settled_man_days");
            BigDecimal cost = dailyCost(userId, projectId);
            BigDecimal labor = manDays == null ? BigDecimal.ZERO
                    : manDays.multiply(cost).setScale(2, RoundingMode.HALF_UP);
            jdbcTemplate.update("UPDATE channel_project_member_share SET daily_cost_snapshot=?, settled_labor_cost=?,"
                            + " frozen=b'1', updater=? WHERE id=? AND tenant_id=?",
                    cost, labor, actor, ((Number) share.get("id")).longValue(), ChannelTenantContext.tenantId());
        }
        businessGuard.record(null, "project", projectId, "member_share_freeze", null,
                Map.of("members", shares.size()), "结项冻结成员贡献与人工成本");
    }

    /** 重建一版实时数据（未冻结时） */
    private void rebuild(Long projectId, Map<String, Object> project) {
        Long tenant = ChannelTenantContext.tenantId();
        BigDecimal factor = (BigDecimal) project.get("man_day_factor_snapshot");
        if (factor == null) {
            factor = new BigDecimal("1.2");
        }
        // 参与人：项目负责人 + Codeup 提交人 + 交付事项处理人/验证人
        Map<Long, Map<String, Object>> members = new LinkedHashMap<>();
        Long owner = project.get("owner_user_id") == null ? null : ((Number) project.get("owner_user_id")).longValue();
        if (owner != null) {
            members.put(owner, new LinkedHashMap<>());
        }
        String ownerExpr = "COALESCE(CAST(c.user_id AS CHAR), LOWER(NULLIF(c.author_email,'')))";
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT c.user_id, COUNT(DISTINCT CONCAT(" + ownerExpr + ", '|', DATE(c.committed_at))) active_days"
                        + " FROM channel_dev_commit c JOIN channel_dev_repository r ON r.id=c.repository_id AND r.tenant_id=c.tenant_id"
                        + " WHERE r.project_id=? AND r.tenant_id=? AND r.deleted=0 AND c.deleted=0 AND c.user_id IS NOT NULL"
                        + " GROUP BY c.user_id", projectId, tenant)) {
            Long userId = ((Number) row.get("user_id")).longValue();
            Map<String, Object> member = members.computeIfAbsent(userId, key -> new LinkedHashMap<>());
            int days = ((Number) row.get("active_days")).intValue();
            member.put("codeup_active_days", days);
            member.put("auto_dev_man_days", BigDecimal.valueOf(days).multiply(factor).setScale(2, RoundingMode.HALF_UP));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT assignee_user_id AS user_id, SUM(CASE WHEN item_kind='bug' THEN 1 ELSE 0 END) bugs, COUNT(*) total,"
                        + " SUM(COALESCE(actual_man_days, estimated_man_days)) man_days"
                        + " FROM channel_delivery_item"
                        + " WHERE tenant_id=? AND project_id=? AND deleted=0 AND status='closed'"
                        + " AND assignee_user_id IS NOT NULL GROUP BY assignee_user_id",
                tenant, projectId)) {
            Long userId = ((Number) row.get("user_id")).longValue();
            Map<String, Object> member = members.computeIfAbsent(userId, key -> new LinkedHashMap<>());
            member.put("closed_item_count", ((Number) row.get("total")).intValue());
            member.put("closed_bug_count", ((Number) row.get("bugs")).intValue());
            member.put("impl_task_man_days", row.get("man_days") == null ? BigDecimal.ZERO : (BigDecimal) row.get("man_days"));
        }

        for (Map.Entry<Long, Map<String, Object>> entry : members.entrySet()) {
            Long userId = entry.getKey();
            Map<String, Object> m = entry.getValue();
            int codeupDays = intOf(m.get("codeup_active_days"));
            BigDecimal devDays = decimalOf(m.get("auto_dev_man_days"));
            BigDecimal implDays = decimalOf(m.get("impl_task_man_days"));
            // 有代码提交的以 Codeup 折算人天为基准；纯实施按关单人天
            BigDecimal settled = codeupDays > 0 ? devDays : implDays;
            jdbcTemplate.update("INSERT INTO channel_project_member_share(project_id, user_id, member_role,"
                            + " codeup_active_days, auto_dev_man_days, closed_item_count, closed_bug_count,"
                            + " impl_task_man_days, settled_man_days, creator, updater, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)"
                            + " ON DUPLICATE KEY UPDATE codeup_active_days=VALUES(codeup_active_days),"
                            + " auto_dev_man_days=VALUES(auto_dev_man_days), closed_item_count=VALUES(closed_item_count),"
                            + " closed_bug_count=VALUES(closed_bug_count), impl_task_man_days=VALUES(impl_task_man_days),"
                            + " settled_man_days=COALESCE(channel_project_member_share.settled_man_days, VALUES(settled_man_days)),"
                            + " updater=VALUES(updater)",
                    projectId, userId, codeupDays > 0 ? "dev" : "impl", codeupDays, devDays,
                    intOf(m.get("closed_item_count")), intOf(m.get("closed_bug_count")), implDays, settled,
                    String.valueOf(businessGuard.actor()), String.valueOf(businessGuard.actor()), tenant);
        }
        recalcPercent(projectId);
    }

    /** 贡献占比 = 个人核定人天 / 合计 */
    private void recalcPercent(Long projectId) {
        BigDecimal total = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(settled_man_days),0)"
                        + " FROM channel_project_member_share WHERE tenant_id=? AND project_id=? AND deleted=0",
                BigDecimal.class, ChannelTenantContext.tenantId(), projectId);
        if (total == null || total.signum() <= 0) {
            jdbcTemplate.update("UPDATE channel_project_member_share SET contribution_percent=0"
                            + " WHERE tenant_id=? AND project_id=? AND deleted=0",
                    ChannelTenantContext.tenantId(), projectId);
            return;
        }
        jdbcTemplate.update("UPDATE channel_project_member_share SET contribution_percent="
                        + " ROUND(COALESCE(settled_man_days,0)/?*100, 2) WHERE tenant_id=? AND project_id=? AND deleted=0",
                total, ChannelTenantContext.tenantId(), projectId);
    }

    /**
     * 读出（按三段可见性裁剪）：
     * 总控看全部含金额；PM 看人天与占比、金额为 null；研发/实施只看自己那一行。
     */
    private List<Map<String, Object>> rows(Long projectId, boolean frozen) {
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        // 看全员要求有「核定」权限（总控 / PM）或 secret；研发 / 实施即便有 query 也只看自己那一行。
        // 不能用 project:query 判断——研发也有该权限，会看到全员横向排名（方案明确禁止）。
        boolean canViewAll = secret || businessGuard.hasPermission("channel:member-share:settle");
        Long actor = businessGuard.actor();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT s.*, u.nickname FROM channel_project_member_share s"
                        + " LEFT JOIN system_users u ON u.id=s.user_id AND u.deleted=0"
                        + " WHERE s.tenant_id=? AND s.project_id=? AND s.deleted=0 ORDER BY s.settled_man_days DESC",
                ChannelTenantContext.tenantId(), projectId)) {
            Long userId = ((Number) row.get("user_id")).longValue();
            boolean self = userId.equals(actor);
            // 有查询权限（总控 / PM）看本项目全员；没有的（研发 / 实施）只看自己那一行
            if (!self && !canViewAll) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", userId);
            item.put("nickname", row.get("nickname"));
            item.put("memberRole", row.get("member_role"));
            item.put("codeupActiveDays", row.get("codeup_active_days"));
            item.put("autoDevManDays", row.get("auto_dev_man_days"));
            item.put("closedItemCount", row.get("closed_item_count"));
            item.put("closedBugCount", row.get("closed_bug_count"));
            item.put("implTaskManDays", row.get("impl_task_man_days"));
            item.put("settledManDays", row.get("settled_man_days"));
            item.put("contributionPercent", row.get("contribution_percent"));
            // 金额三档只给总控：结项看冻结值，进行中按当前日成本实时估算
            boolean frozenRow = Boolean.TRUE.equals(row.get("frozen"));
            BigDecimal manDays = (BigDecimal) row.get("settled_man_days");
            if (secret) {
                if (frozenRow) {
                    item.put("dailyCostSnapshot", row.get("daily_cost_snapshot"));
                    item.put("settledLaborCost", row.get("settled_labor_cost"));
                } else {
                    BigDecimal cost = dailyCost(userId, projectId);
                    item.put("dailyCostSnapshot", cost);
                    item.put("settledLaborCost", manDays == null ? BigDecimal.ZERO
                            : manDays.multiply(cost).setScale(2, RoundingMode.HALF_UP));
                }
            } else {
                item.put("dailyCostSnapshot", null);
                item.put("settledLaborCost", null);
            }
            item.put("frozen", row.get("frozen"));
            list.add(item);
        }
        return list;
    }

    /** 员工日成本；没配就走本项目立项快照单价（不能取全库最大值，否则老项目会被新单价带偏） */
    private BigDecimal dailyCost(Long userId, Long projectId) {
        List<BigDecimal> ids = jdbcTemplate.queryForList("SELECT daily_cost FROM channel_member_cost_profile"
                        + " WHERE tenant_id=? AND user_id=? AND deleted=0", BigDecimal.class,
                ChannelTenantContext.tenantId(), userId);
        if (!ids.isEmpty()) {
            return ids.get(0);
        }
        List<BigDecimal> snapshot = jdbcTemplate.queryForList(
                "SELECT COALESCE(man_day_cost_snapshot, 1200) FROM channel_project WHERE id=? AND tenant_id=?",
                BigDecimal.class, projectId, ChannelTenantContext.tenantId());
        return snapshot.isEmpty() ? new BigDecimal("1200") : snapshot.get(0);
    }

    private Map<String, Object> loadProject(Long projectId) {
        Map<String, Object> row = jdbcTemplate.queryForList(
                        "SELECT id, name, owner_user_id, man_day_factor_snapshot, man_day_cost_snapshot, status,"
                                + " (status='closed') AS frozen_project FROM channel_project"
                                + " WHERE id=? AND tenant_id=? AND deleted=0",
                        projectId, ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(PROJECT_NOT_EXISTS));
        return row;
    }

    private static int intOf(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static BigDecimal decimalOf(Object value) {
        if (value == null) return BigDecimal.ZERO;
        return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
    }

    /** 日成本档位保存（仅总控） */
    @Transactional(rollbackFor = Exception.class)
    public void saveCostProfile(Long userId, String roleType, BigDecimal dailyCost, String remark) {
        businessGuard.requirePermission("channel:member-cost:manage");
        if (!List.of("dev", "pm", "impl").contains(roleType)) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "岗位只能是研发/项目经理/实施");
        }
        businessGuard.amount(dailyCost, true);
        jdbcTemplate.update("INSERT INTO channel_member_cost_profile(user_id, role_type, daily_cost, remark,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE role_type=VALUES(role_type), daily_cost=VALUES(daily_cost),"
                        + " remark=VALUES(remark), deleted=b'0', updater=VALUES(updater)",
                userId, roleType, dailyCost, StrUtil.maxLength(StrUtil.trimToNull(remark), 255),
                String.valueOf(businessGuard.actor()), String.valueOf(businessGuard.actor()),
                ChannelTenantContext.tenantId());
    }

    /** 日成本档位列表（仅总控） */
    public List<Map<String, Object>> costProfiles() {
        businessGuard.requirePermission("channel:member-cost:manage");
        return jdbcTemplate.queryForList("SELECT p.*, u.nickname FROM channel_member_cost_profile p"
                        + " LEFT JOIN system_users u ON u.id=p.user_id AND u.deleted=0"
                        + " WHERE p.tenant_id=? AND p.deleted=0 ORDER BY p.id",
                ChannelTenantContext.tenantId());
    }
}
