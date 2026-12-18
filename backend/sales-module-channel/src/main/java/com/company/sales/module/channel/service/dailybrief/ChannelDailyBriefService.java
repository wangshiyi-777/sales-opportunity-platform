package com.company.sales.module.channel.service.dailybrief;

import com.company.sales.module.channel.controller.admin.dailybrief.vo.DailyBriefRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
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

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelReminderService reminderService;
    /** 十期方向一：简报生成后按人推送，失败不阻断简报 */
    @Resource
    private com.company.sales.module.channel.service.push.ChannelPushDigestService pushDigestService;
    /** 十期 Batch 2：简报生成后按角色群推送零金额汇总，失败不阻断简报 */
    @Resource
    private com.company.sales.module.channel.service.push.ChannelPushRoleGroupService roleGroupService;

    /** 页面：今天的简报，没有则实时生成并保存 */
    public DailyBriefRespVO today() {
        businessGuard.requirePermission("channel:debt:query");
        return todayInternal();
    }

    /** 系统任务入口：为当前租户生成今天的简报 */
    public int generateToday() {
        // 先刷新待办箱，再按待办出简报
        reminderService.scanAsSystem();
        todayInternal();
        // 十期方向一：简报落库后再按人推送到 Webhook。整体 try/catch，
        // 推送失败（网络、平台限流、配置错）绝不影响简报本身生成。
        try {
            pushDigestService.pushDigestAll();
        } catch (RuntimeException error) {
            // 推送属附加能力，异常只记录不外抛
            org.slf4j.LoggerFactory.getLogger(ChannelDailyBriefService.class)
                    .warn("[generateToday][主动推送异常：{}]", error.getMessage());
        }
        // 十期 Batch 2：角色群零金额推送，独立 try/catch，绝不阻塞简报与个人推送
        try {
            roleGroupService.pushAll();
        } catch (RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger(ChannelDailyBriefService.class)
                    .warn("[角色群推送] 每日推送异常: {}", error.getMessage());
        }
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
        // 每次查看都按当前待办重算：处理掉的事项马上从简报里消失；当天只保留一条，原地更新
        String content = compute(today);
        jdbcTemplate.update("INSERT INTO channel_daily_brief(brief_date,content,creator,updater,tenant_id) VALUES(?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE content=VALUES(content),updater=VALUES(updater)",
                Date.valueOf(today), content, "system", "system", tenant);
        DailyBriefRespVO vo = existing.isEmpty() ? new DailyBriefRespVO() : existing.get(0);
        vo.setBriefDate(today);
        vo.setContent(content);
        return vo;
    }

    /**
     * 简报就是待办箱的今日视图：到今天为止该处理的待办（逾期在前），外加未来 3 天将到期的条数。
     * 待办由提醒扫描统一生成（到期应收、还款承诺、诉讼时效、签了未开票、应付可付等），简报不再自己查一套。
     */
    private String compute(LocalDate date) {
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> due = jdbcTemplate.queryForList("SELECT title, due_time FROM channel_task"
                        + " WHERE tenant_id=? AND deleted=0 AND status IN ('pending','processing') AND due_time<?"
                        + " ORDER BY due_time, id LIMIT 30",
                tenant, Date.valueOf(date.plusDays(1)));
        Integer upcoming = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_task WHERE tenant_id=? AND deleted=0"
                        + " AND status IN ('pending','processing') AND due_time>=? AND due_time<?",
                Integer.class, tenant, Date.valueOf(date.plusDays(1)), Date.valueOf(date.plusDays(4)));
        StringBuilder sb = new StringBuilder();
        sb.append("【每日简报 ").append(date).append("】");
        if (due.isEmpty()) {
            sb.append("今天没有要处理的待办");
            sb.append(upcoming != null && upcoming > 0 ? "，未来 3 天有 " + upcoming + " 条到期。" : "，安心推进。");
            return sb.toString();
        }
        long overdue = due.stream().filter(row -> toDate(row.get("due_time")).isBefore(date)).count();
        sb.append("今天要处理 ").append(due.size()).append(" 条待办");
        if (overdue > 0) {
            sb.append("（其中已逾期 ").append(overdue).append(" 条）");
        }
        if (upcoming != null && upcoming > 0) {
            sb.append("，未来 3 天还有 ").append(upcoming).append(" 条到期");
        }
        sb.append("。");
        for (Map<String, Object> row : due) {
            LocalDate dueDate = toDate(row.get("due_time"));
            long late = java.time.temporal.ChronoUnit.DAYS.between(dueDate, date);
            sb.append("\n- ").append(late > 0 ? "[逾期 " + late + " 天] " : "").append(row.get("title"));
        }
        return sb.toString();
    }

    private static LocalDate toDate(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.time.LocalDateTime time) {
            return time.toLocalDate();
        }
        return LocalDate.now();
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
