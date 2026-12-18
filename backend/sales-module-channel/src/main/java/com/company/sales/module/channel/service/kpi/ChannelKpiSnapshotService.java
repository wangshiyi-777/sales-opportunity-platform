package com.company.sales.module.channel.service.kpi;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.kpi.vo.ChannelWeeklyReportRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.metrics.ChannelBossMetricsService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

/**
 * 老板周报：每周一生成四个问题（签了未签、签了未收、合同/已收/未收、电信欠我们）的答案和环比，
 * 以及本周回款/还款/新签和风险前三，写入 {@code channel_kpi_snapshot}。
 */
@Service
public class ChannelKpiSnapshotService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelBossMetricsService metricsService;

    /** 页面查询：返回本周（含环比），没有快照时实时计算 */
    public ChannelWeeklyReportRespVO weekly() {
        businessGuard.requirePermission("channel:debt:query");
        LocalDate week = currentWeekStart();
        List<ChannelWeeklyReportRespVO> existing = jdbcTemplate.query("SELECT * FROM channel_kpi_snapshot"
                        + " WHERE tenant_id=? AND deleted=0 AND stat_week=?",
                (rs, index) -> map(rs.getDate("stat_week"), rs.getBigDecimal("contract_amount"), rs.getBigDecimal("received_amount"),
                        rs.getBigDecimal("unreceived_amount"), rs.getBigDecimal("outstanding_amount"), rs.getInt("unsigned_count"),
                        rs.getInt("signed_not_received_count"), rs.getBigDecimal("week_receipt_amount"),
                        rs.getBigDecimal("week_repayment_amount"), rs.getInt("week_new_contract_count"),
                        rs.getString("risk_summary"), rs.getString("report_text"), rs.getBigDecimal("week_sign_amount")),
                ChannelTenantContext.tenantId(), Date.valueOf(week));
        ChannelWeeklyReportRespVO vo = existing.isEmpty() ? compute(week) : existing.get(0);
        backfillWeekSignAmount(vo);
        applyDelta(vo, week);
        return vo;
    }

    public List<ChannelWeeklyReportRespVO> history(int limit) {
        businessGuard.requirePermission("channel:debt:query");
        List<ChannelWeeklyReportRespVO> rows = jdbcTemplate.query("SELECT * FROM channel_kpi_snapshot WHERE tenant_id=? AND deleted=0"
                        + " ORDER BY stat_week DESC LIMIT " + Math.min(Math.max(limit, 1), 52),
                (rs, index) -> map(rs.getDate("stat_week"), rs.getBigDecimal("contract_amount"), rs.getBigDecimal("received_amount"),
                        rs.getBigDecimal("unreceived_amount"), rs.getBigDecimal("outstanding_amount"), rs.getInt("unsigned_count"),
                        rs.getInt("signed_not_received_count"), rs.getBigDecimal("week_receipt_amount"),
                        rs.getBigDecimal("week_repayment_amount"), rs.getInt("week_new_contract_count"),
                        rs.getString("risk_summary"), rs.getString("report_text"), rs.getBigDecimal("week_sign_amount")),
                ChannelTenantContext.tenantId());
        // 历史快照的 week_sign_amount 为 NULL 时，按签约日重算并回填，避免前端「本周签约」空白或误显示 0
        rows.forEach(this::backfillWeekSignAmount);
        return rows;
    }

    /**
     * 老快照没有 week_sign_amount（NULL）时，按 stat_week 起的一周、以签约日统计本周新签金额，回填并存库。
     * 计算不出来（statWeek 为空）时保留 null，前端显示「—」。
     */
    private void backfillWeekSignAmount(ChannelWeeklyReportRespVO vo) {
        if (vo == null || vo.getWeekSignAmount() != null || vo.getStatWeek() == null) {
            return;
        }
        LocalDate week = vo.getStatWeek();
        ChannelBossMetricsService.PeriodMetrics period = metricsService.period(week, week.plusDays(7));
        BigDecimal amount = period == null || period.getSignedAmount() == null ? BigDecimal.ZERO : period.getSignedAmount();
        vo.setWeekSignAmount(amount);
        // 只在仍为 NULL 时回填，避免并发/重复调用把已存的真实值（含手工修过的）覆盖成「按当前数据补算」的结果
        jdbcTemplate.update("UPDATE channel_kpi_snapshot SET week_sign_amount=? WHERE tenant_id=? AND deleted=0 AND stat_week=? AND week_sign_amount IS NULL",
                amount, ChannelTenantContext.tenantId(), Date.valueOf(week));
    }

    /**
     * E-78：复盘「渠道贡献前五」——按渠道统计某月与上月的到账（已确认到账，口径与看板回款一致）。
     *
     * <p>渠道名只在调用人能看到渠道时才给（看不到的人这一块整条不显示，而不是把别人渠道画成「未指定」）。
     *
     * @param month 形如 2026-12；为空取当月
     */
    public List<java.util.Map<String, Object>> channelContrib(String month) {
        businessGuard.requirePermission("channel:debt:query");
        LocalDate start = parseMonth(month);
        LocalDate lastStart = start.minusMonths(1);
        LocalDate end = start.plusMonths(1);
        String sql = "SELECT op.primary_channel_party_id AS channel_party_id,"
                + " (SELECT cp.name FROM channel_party cp WHERE cp.id=op.primary_channel_party_id"
                + "   AND cp.tenant_id=? AND cp.deleted=0) channel_name,"
                + " COALESCE(SUM(CASE WHEN r.received_time>=? AND r.received_time<? THEN r.amount ELSE 0 END),0) amount,"
                + " COALESCE(SUM(CASE WHEN r.received_time>=? AND r.received_time<? THEN r.amount ELSE 0 END),0) last_amount"
                + " FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id AND op.deleted=0"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND r.received_time>=? AND r.received_time<?"
                + " AND " + businessGuard.visibility("op", false)
                + " GROUP BY op.primary_channel_party_id HAVING amount>0 OR last_amount>0 ORDER BY amount DESC LIMIT 20";
        return jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId(),
                Date.valueOf(start), Date.valueOf(end), Date.valueOf(lastStart), Date.valueOf(start),
                ChannelTenantContext.tenantId(), Date.valueOf(lastStart), Date.valueOf(end));
    }

    private LocalDate parseMonth(String month) {
        try {
            return java.time.YearMonth.parse(month == null || month.isBlank() ? java.time.YearMonth.now().toString() : month).atDay(1);
        } catch (Exception ignore) {
            return java.time.YearMonth.now().atDay(1);
        }
    }

    /** 系统任务入口：为本周生成并保存快照 */
    public int recompute() {
        LocalDate week = currentWeekStart();
        ChannelWeeklyReportRespVO vo = compute(week);
        save(vo);
        return 1;
    }

    private void applyDelta(ChannelWeeklyReportRespVO vo, LocalDate week) {
        List<ChannelWeeklyReportRespVO> prev = jdbcTemplate.query("SELECT * FROM channel_kpi_snapshot"
                        + " WHERE tenant_id=? AND deleted=0 AND stat_week<? ORDER BY stat_week DESC LIMIT 1",
                (rs, index) -> map(rs.getDate("stat_week"), rs.getBigDecimal("contract_amount"), rs.getBigDecimal("received_amount"),
                        rs.getBigDecimal("unreceived_amount"), rs.getBigDecimal("outstanding_amount"), rs.getInt("unsigned_count"),
                        rs.getInt("signed_not_received_count"), rs.getBigDecimal("week_receipt_amount"),
                        rs.getBigDecimal("week_repayment_amount"), rs.getInt("week_new_contract_count"),
                        rs.getString("risk_summary"), rs.getString("report_text"), rs.getBigDecimal("week_sign_amount")),
                ChannelTenantContext.tenantId(), Date.valueOf(week));
        if (!prev.isEmpty()) {
            vo.setOutstandingDelta(vo.getOutstandingAmount().subtract(prev.get(0).getOutstandingAmount()));
            vo.setUnreceivedDelta(vo.getUnreceivedAmount().subtract(prev.get(0).getUnreceivedAmount()));
        }
    }

    private ChannelWeeklyReportRespVO compute(LocalDate week) {
        // 四个数与本周数字全部取统一指标，保证和看板、欠款页一致
        ChannelBossMetricsService.BossMetrics now = metricsService.current();
        ChannelBossMetricsService.PeriodMetrics thisWeek = metricsService.period(week, week.plusDays(7));
        BigDecimal contract = now.getContractAmount();
        BigDecimal received = now.getReceivedAmount();
        BigDecimal outstanding = now.getOutstandingAmount();
        Integer unsigned = now.getWonNotSignedCount();
        Integer signedNotReceived = now.getSignedNotReceivedCount();
        BigDecimal weekReceipt = thisWeek.getReceiptAmount();
        BigDecimal weekRepayment = thisWeek.getRepaymentAmount();
        Integer weekNewContract = thisWeek.getSignedCount();
        BigDecimal weekSignAmount = thisWeek.getSignedAmount();

        ChannelWeeklyReportRespVO vo = new ChannelWeeklyReportRespVO();
        vo.setStatWeek(week);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(now.getUnreceivedAmount());
        vo.setOutstandingAmount(outstanding);
        vo.setUnsignedCount(unsigned == null ? 0 : unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived == null ? 0 : signedNotReceived);
        vo.setWeekReceiptAmount(weekReceipt == null ? BigDecimal.ZERO : weekReceipt);
        vo.setWeekRepaymentAmount(weekRepayment == null ? BigDecimal.ZERO : weekRepayment);
        vo.setWeekNewContractCount(weekNewContract == null ? 0 : weekNewContract);
        vo.setWeekSignAmount(weekSignAmount == null ? BigDecimal.ZERO : weekSignAmount);
        vo.setRiskSummary(riskSummary(vo));
        vo.setReportText(reportText(vo));
        return vo;
    }

    private static String riskSummary(ChannelWeeklyReportRespVO vo) {
        StringBuilder sb = new StringBuilder();
        if (vo.getUnsignedCount() > 0) {
            sb.append("电信签了还没跟我们签 ").append(vo.getUnsignedCount()).append(" 个；");
        }
        if (vo.getSignedNotReceivedCount() > 0) {
            sb.append("签了还没收款 ").append(vo.getSignedNotReceivedCount()).append(" 个；");
        }
        if (vo.getOutstandingAmount().signum() > 0) {
            sb.append("电信还欠 ").append(vo.getOutstandingAmount().toPlainString()).append(" 元");
        }
        return sb.length() == 0 ? "本周无重点风险" : sb.toString();
    }

    private static String reportText(ChannelWeeklyReportRespVO vo) {
        return "【渠道周报 " + vo.getStatWeek() + " 起】\n"
                + "1. 电信签了、还没跟我们签：" + vo.getUnsignedCount() + " 个\n"
                + "2. 签了还没收款：" + vo.getSignedNotReceivedCount() + " 个\n"
                + "3. 合同总额 " + vo.getContractAmount().toPlainString() + " 元，已收 " + vo.getReceivedAmount().toPlainString()
                + " 元，未收 " + vo.getUnreceivedAmount().toPlainString() + " 元\n"
                + "4. 电信欠我们 " + vo.getOutstandingAmount().toPlainString() + " 元\n"
                + "本周回款 " + vo.getWeekReceiptAmount().toPlainString() + " 元，电信还款 "
                + vo.getWeekRepaymentAmount().toPlainString() + " 元，新签本方合同 " + vo.getWeekNewContractCount() + " 份\n"
                + "风险：" + vo.getRiskSummary();
    }

    private void save(ChannelWeeklyReportRespVO vo) {
        Long tenant = ChannelTenantContext.tenantId();
        jdbcTemplate.update("INSERT INTO channel_kpi_snapshot(stat_week,contract_amount,received_amount,unreceived_amount,"
                        + "outstanding_amount,unsigned_count,signed_not_received_count,week_receipt_amount,week_repayment_amount,"
                        + "week_new_contract_count,week_sign_amount,risk_summary,report_text,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE contract_amount=VALUES(contract_amount),received_amount=VALUES(received_amount),"
                        + "unreceived_amount=VALUES(unreceived_amount),outstanding_amount=VALUES(outstanding_amount),"
                        + "unsigned_count=VALUES(unsigned_count),signed_not_received_count=VALUES(signed_not_received_count),"
                        + "week_receipt_amount=VALUES(week_receipt_amount),week_repayment_amount=VALUES(week_repayment_amount),"
                        + "week_new_contract_count=VALUES(week_new_contract_count),week_sign_amount=VALUES(week_sign_amount),risk_summary=VALUES(risk_summary),"
                        + "report_text=VALUES(report_text),updater=VALUES(updater)",
                Date.valueOf(vo.getStatWeek()), vo.getContractAmount(), vo.getReceivedAmount(), vo.getUnreceivedAmount(),
                vo.getOutstandingAmount(), vo.getUnsignedCount(), vo.getSignedNotReceivedCount(), vo.getWeekReceiptAmount(),
                vo.getWeekRepaymentAmount(), vo.getWeekNewContractCount(), vo.getWeekSignAmount(), vo.getRiskSummary(), vo.getReportText(),
                "system", "system", tenant);
    }

    private static ChannelWeeklyReportRespVO map(Date statWeek, BigDecimal contract, BigDecimal received, BigDecimal unreceived,
                                                 BigDecimal outstanding, int unsigned, int signedNotReceived, BigDecimal weekReceipt,
                                                 BigDecimal weekRepayment, int weekNewContract, String risk, String report,
                                                 BigDecimal weekSignAmount) {
        ChannelWeeklyReportRespVO vo = new ChannelWeeklyReportRespVO();
        vo.setStatWeek(statWeek == null ? null : statWeek.toLocalDate());
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(unreceived);
        vo.setOutstandingAmount(outstanding);
        vo.setUnsignedCount(unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived);
        vo.setWeekReceiptAmount(weekReceipt);
        vo.setWeekRepaymentAmount(weekRepayment);
        vo.setWeekNewContractCount(weekNewContract);
        // 历史快照没有这个字段时为 null：保留 null，由上层按需重算回填，前端显示「—」，不能把 null 当 0
        vo.setWeekSignAmount(weekSignAmount);
        vo.setRiskSummary(risk);
        vo.setReportText(report);
        return vo;
    }

    private static LocalDate currentWeekStart() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
