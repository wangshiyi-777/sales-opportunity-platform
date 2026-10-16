package com.company.sales.module.channel.service.mobile;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 移动端查询：首页（我的待办/今日跟进/金额）、商机列表与详情。
 *
 * <p>全部只读，按当前用户的商机可见范围过滤；时间字段统一转成毫秒时间戳，便于 H5 直接格式化。
 */
@Service
public class ChannelMobileQueryService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelAmountService amountService;

    public Map<String, Object> home() {
        businessGuard.requirePermission("channel:assistant:query");
        Long actor = businessGuard.actor();
        Long tenant = tenant();
        String vis = businessGuard.visibility("op", false);
        Map<String, Object> home = new LinkedHashMap<>();
        // 待办箱：商机待办按可见范围；渠道级待办（还款承诺、诉讼时效）没有商机，按负责人本人
        home.put("tasks", rows(jdbcTemplate.queryForList("SELECT task.id, task.opportunity_id, COALESCE(op.name, party.name) AS opportunity_name,"
                + " task.kind, task.title, task.content, task.due_time, task.status, task.lock_version FROM channel_task task"
                + " LEFT JOIN channel_opportunity op ON op.id=task.opportunity_id AND op.tenant_id=task.tenant_id AND op.deleted=0"
                + " LEFT JOIN channel_party party ON party.id=task.channel_party_id AND party.tenant_id=task.tenant_id"
                + " WHERE task.tenant_id=? AND task.deleted=0 AND task.owner_user_id=? AND task.status IN ('pending','processing')"
                + " AND ((task.opportunity_id IS NULL) OR (op.id IS NOT NULL AND " + vis + "))"
                + " ORDER BY task.due_time IS NULL, task.due_time, task.id LIMIT 50", tenant, actor)));
        home.put("followUps", rows(jdbcTemplate.queryForList("SELECT op.id, op.name, op.stage, op.next_follow_up_time, op.next_action,"
                + " op.last_follow_up_time FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.owner_user_id=?"
                + " AND op.stage IN ('new','discovery','proposal','quotation','negotiation') AND op.next_follow_up_time IS NOT NULL"
                + " AND op.next_follow_up_time < ? AND " + vis + " ORDER BY op.next_follow_up_time LIMIT 30",
                tenant, actor, LocalDate.now().plusDays(1).atStartOfDay())));
        ChannelAmountSummaryVO amounts = amountService.summarize(null, actor);
        home.put("amounts", amounts);
        return home;
    }

    public List<Map<String, Object>> opportunities(String keyword, Boolean mine, Integer limit) {
        businessGuard.requirePermission("channel:assistant:query");
        StringBuilder sql = new StringBuilder("SELECT op.id, op.code, op.name, op.stage, op.owner_user_id, op.last_follow_up_time,"
                + " op.next_follow_up_time, op.next_action, op.customer_budget, op.update_time FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND " + businessGuard.visibility("op", false));
        List<Object> args = new ArrayList<>();
        args.add(tenant());
        if (StrUtil.isNotBlank(keyword)) {
            sql.append(" AND (op.name LIKE ? OR op.code LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (Boolean.TRUE.equals(mine)) {
            sql.append(" AND op.owner_user_id=?");
            args.add(businessGuard.actor());
        }
        int size = limit == null ? 30 : Math.max(1, Math.min(limit, 100));
        sql.append(" ORDER BY op.stage IN ('won','lost'), op.update_time DESC LIMIT ").append(size);
        return rows(jdbcTemplate.queryForList(sql.toString(), args.toArray()));
    }

    public Map<String, Object> opportunity(Long id) {
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(id, false);
        Long tenant = tenant();
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("opportunity", row(jdbcTemplate.queryForMap("SELECT op.id, op.code, op.name, op.stage, op.owner_user_id, op.source,"
                + " op.customer_budget, op.awarded_amount, op.expected_sign_date, op.last_follow_up_time, op.next_follow_up_time,"
                + " op.next_action, op.lock_version, party.name AS channel_name FROM channel_opportunity op"
                + " LEFT JOIN channel_party party ON party.id=op.primary_channel_party_id AND party.tenant_id=op.tenant_id AND party.deleted=0"
                + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", id, tenant)));
        detail.put("amounts", amountService.opportunitySummary(id));
        detail.put("followUps", rows(jdbcTemplate.queryForList("SELECT id, occurred_time, method, content, next_action, author_user_id"
                + " FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=? AND deleted=0 ORDER BY occurred_time DESC LIMIT 10", id, tenant)));
        detail.put("tasks", rows(jdbcTemplate.queryForList("SELECT id, kind, title, due_time, status, owner_user_id, lock_version FROM channel_task"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status IN ('pending','processing') ORDER BY due_time", id, tenant)));
        detail.put("pendingRequirementCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_requirement WHERE opportunity_id=?"
                + " AND tenant_id=? AND deleted=0 AND status='pending'", Long.class, id, tenant));
        detail.put("contacts", rows(jdbcTemplate.queryForList("SELECT contact.id, contact.name, party.name AS party_name, link.role"
                + " FROM channel_opportunity_party link JOIN channel_party party ON party.id=link.party_id AND party.tenant_id=link.tenant_id"
                + " AND party.deleted=0 JOIN channel_party_contact contact ON contact.party_id=party.id AND contact.tenant_id=party.tenant_id"
                + " AND contact.deleted=0 WHERE link.opportunity_id=? AND link.tenant_id=? AND link.deleted=0 ORDER BY contact.id LIMIT 30", id, tenant)));
        return detail;
    }

    /** 列名转驼峰、时间转毫秒，方便前端直接使用 */
    private List<Map<String, Object>> rows(List<Map<String, Object>> rows) {
        return rows.stream().map(this::row).toList();
    }

    private Map<String, Object> row(Map<String, Object> source) {
        Map<String, Object> target = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            Object converted = value;
            if (value instanceof java.sql.Timestamp timestamp) {
                converted = timestamp.getTime();
            } else if (value instanceof java.time.LocalDateTime time) {
                converted = java.sql.Timestamp.valueOf(time).getTime();
            } else if (value instanceof java.sql.Date date) {
                converted = date.toLocalDate().toString();
            } else if (value instanceof LocalDate date) {
                converted = date.toString();
            }
            target.put(StrUtil.toCamelCase(key.toLowerCase()), converted);
        });
        return target;
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
