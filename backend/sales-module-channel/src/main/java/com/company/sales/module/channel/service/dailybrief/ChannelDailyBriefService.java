package com.company.sales.module.channel.service.dailybrief;

import com.company.sales.module.channel.controller.admin.dailybrief.vo.DailyBriefRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 每日一句话简报（第 26 条）：汇总当天到期的应收计划、到期还款承诺，以及接近诉讼时效的项目，
 * 生成一句话正文，按租户 + 日期唯一保存到 {@code channel_daily_brief}。
 *
 * <p>说明：第 53 条「诉讼时效」的完整口径（对账确认、书面承诺、发函等中断事件）尚未落地，
 * 这里以 {@code channel_opportunity.debt_since_date} + 3 年作为参考起点做近似提醒。
 */
@Service
public class ChannelDailyBriefService {

    private static final int LIMITATION_WARN_DAYS = 180;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 页面：今天的简报，没有则实时生成并保存 */
    public DailyBriefRespVO today() {
        businessGuard.requirePermission("channel:debt:query");
        return todayInternal();
    }

    /** 系统任务入口：为当前租户生成今天的简报 */
    public int generateToday() {
        todayInternal();
        return 1;
    }

    public List<DailyBriefRespVO> list(int limit) {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT * FROM channel_daily_brief WHERE tenant_id=? AND deleted=0"
                        + " ORDER BY brief_date DESC LIMIT " + Math.min(Math.max(limit, 1), 60),
                (rs, index) -> {
                    DailyBriefRespVO vo = new DailyBriefRespVO();
                    vo.setId(rs.getLong("id"));
                    Date date = rs.getDate("brief_date");
                    vo.setBriefDate(date == null ? null : date.toLocalDate());
                    vo.setContent(rs.getString("content"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    private DailyBriefRespVO todayInternal() {
        LocalDate today = LocalDate.now();
        Long tenant = ChannelTenantContext.tenantId();
        List<DailyBriefRespVO> existing = jdbcTemplate.query("SELECT * FROM channel_daily_brief WHERE tenant_id=? AND deleted=0 AND brief_date=?",
                (rs, index) -> {
                    DailyBriefRespVO vo = new DailyBriefRespVO();
                    vo.setId(rs.getLong("id"));
                    Date date = rs.getDate("brief_date");
                    vo.setBriefDate(date == null ? null : date.toLocalDate());
                    vo.setContent(rs.getString("content"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, tenant, Date.valueOf(today));
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        String content = compute(today);
        jdbcTemplate.update("INSERT INTO channel_daily_brief(brief_date,content,creator,updater,tenant_id) VALUES(?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE content=VALUES(content),updater=VALUES(updater)",
                Date.valueOf(today), content, "system", "system", tenant);
        DailyBriefRespVO vo = new DailyBriefRespVO();
        vo.setBriefDate(today);
        vo.setContent(content);
        return vo;
    }

    private String compute(LocalDate date) {
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> plans = jdbcTemplate.queryForList(
                "SELECT op.name AS opportunity_name, plan.name AS plan_name, plan.amount, p.name AS channel_name"
                        + " FROM channel_receivable_plan plan"
                        + " JOIN channel_contract c ON c.id=plan.contract_id AND c.tenant_id=plan.tenant_id AND c.deleted=0"
                        + "   AND c.kind='own' AND c.status IN ('signed','terminated')"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=plan.tenant_id AND op.deleted=0"
                        + " LEFT JOIN channel_party p ON p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id"
                        + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.due_date=?"
                        + "   AND plan.amount > (SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a"
                        + "     WHERE a.receivable_plan_id=plan.id AND a.tenant_id=plan.tenant_id AND a.deleted=0 AND a.status='active')"
                        + " ORDER BY plan.amount DESC",
                tenant, Date.valueOf(date));
        List<Map<String, Object>> promises = jdbcTemplate.queryForList(
                "SELECT pr.amount, pr.contact_name, p.name AS channel_name FROM channel_debt_promise pr"
                        + " LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                        + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial') AND pr.promised_date=?"
                        + " ORDER BY pr.amount DESC",
                tenant, Date.valueOf(date));
        List<Map<String, Object>> limitations = jdbcTemplate.queryForList(
                "SELECT op.name AS opportunity_name, op.debt_since_date, p.name AS channel_name"
                        + " FROM channel_opportunity op"
                        + " LEFT JOIN channel_party p ON p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id"
                        + " WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost' AND op.debt_exempt=0"
                        + "   AND op.debt_since_date IS NOT NULL"
                        + "   AND DATE_ADD(op.debt_since_date, INTERVAL 3 YEAR) BETWEEN ? AND ?"
                        + " ORDER BY op.debt_since_date",
                tenant, Date.valueOf(date), Date.valueOf(date.plusDays(LIMITATION_WARN_DAYS)));

        BigDecimal planTotal = sum(plans, "amount");
        BigDecimal promiseTotal = sum(promises, "amount");
        StringBuilder sb = new StringBuilder();
        sb.append("【每日简报 ").append(date).append("】");
        if (plans.isEmpty() && promises.isEmpty() && limitations.isEmpty()) {
            sb.append("今日无到期事项，安心推进。");
            return sb.toString();
        }
        sb.append("今日到期应收 ").append(plans.size()).append(" 笔（").append(planTotal.toPlainString()).append(" 元）");
        sb.append("；到期承诺 ").append(promises.size()).append(" 笔（").append(promiseTotal.toPlainString()).append(" 元）");
        sb.append("；接近诉讼时效 ").append(limitations.size()).append(" 个。");
        for (Map<String, Object> row : plans) {
            sb.append("\n- 到期应收：").append(channel(row)).append(row.get("opportunity_name"))
                    .append(" · ").append(row.get("plan_name")).append(" ").append(amount(row.get("amount"))).append(" 元");
        }
        for (Map<String, Object> row : promises) {
            sb.append("\n- 到期承诺：").append(channel(row)).append(amount(row.get("amount"))).append(" 元");
            if (row.get("contact_name") != null) {
                sb.append("（").append(row.get("contact_name")).append("）");
            }
        }
        for (Map<String, Object> row : limitations) {
            sb.append("\n- 时效提醒：").append(channel(row)).append(row.get("opportunity_name"))
                    .append(" 欠款产生日 ").append(row.get("debt_since_date")).append("，满 3 年临近");
        }
        return sb.toString();
    }

    private static String channel(Map<String, Object> row) {
        Object name = row.get("channel_name");
        return name == null ? "" : name + " / ";
    }

    private static String amount(Object value) {
        return value == null ? "0" : new BigDecimal(value.toString()).toPlainString();
    }

    private static BigDecimal sum(List<Map<String, Object>> rows, String key) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            if (row.get(key) != null) {
                total = total.add(new BigDecimal(row.get(key).toString()));
            }
        }
        return total;
    }
}
