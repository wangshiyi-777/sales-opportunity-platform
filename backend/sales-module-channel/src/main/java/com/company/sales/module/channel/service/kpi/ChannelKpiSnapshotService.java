package com.company.sales.module.channel.service.kpi;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.kpi.vo.ChannelWeeklyReportRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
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
    private ChannelDebtService debtService;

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
                        rs.getString("risk_summary"), rs.getString("report_text")),
                ChannelTenantContext.tenantId(), Date.valueOf(week));
        ChannelWeeklyReportRespVO vo = existing.isEmpty() ? compute(week) : existing.get(0);
        applyDelta(vo, week);
        return vo;
    }

    public List<ChannelWeeklyReportRespVO> history(int limit) {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT * FROM channel_kpi_snapshot WHERE tenant_id=? AND deleted=0"
                        + " ORDER BY stat_week DESC LIMIT " + Math.min(Math.max(limit, 1), 52),
                (rs, index) -> map(rs.getDate("stat_week"), rs.getBigDecimal("contract_amount"), rs.getBigDecimal("received_amount"),
                        rs.getBigDecimal("unreceived_amount"), rs.getBigDecimal("outstanding_amount"), rs.getInt("unsigned_count"),
                        rs.getInt("signed_not_received_count"), rs.getBigDecimal("week_receipt_amount"),
                        rs.getBigDecimal("week_repayment_amount"), rs.getInt("week_new_contract_count"),
                        rs.getString("risk_summary"), rs.getString("report_text")),
                ChannelTenantContext.tenantId());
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
                        rs.getString("risk_summary"), rs.getString("report_text")),
                ChannelTenantContext.tenantId(), Date.valueOf(week));
        if (!prev.isEmpty()) {
            vo.setOutstandingDelta(vo.getOutstandingAmount().subtract(prev.get(0).getOutstandingAmount()));
            vo.setUnreceivedDelta(vo.getUnreceivedAmount().subtract(prev.get(0).getUnreceivedAmount()));
        }
    }

    private ChannelWeeklyReportRespVO compute(LocalDate week) {
        Long tenant = ChannelTenantContext.tenantId();
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        BigDecimal owed = BigDecimal.ZERO;
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            if (project.getContractAmount() != null) {
                contract = contract.add(project.getContractAmount());
            }
            if (project.getReceivedAmount() != null) {
                received = received.add(project.getReceivedAmount());
            }
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                owed = owed.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                owed = owed.add(project.getCollectionGap());
            }
        }
        BigDecimal repaid = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0", BigDecimal.class, tenant);
        BigDecimal outstanding = owed.subtract(repaid == null ? BigDecimal.ZERO : repaid);

        Integer unsigned = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND op.stage='won' AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id"
                + " AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated'))",
                Integer.class, tenant);
        Integer signedNotReceived = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0"
                + "   AND c.kind='own' AND c.status IN ('signed','terminated')"
                + "   AND (SELECT COALESCE(SUM(amount),0) FROM channel_receipt r WHERE r.opportunity_id=op.id AND r.tenant_id=op.tenant_id"
                + "     AND r.deleted=0 AND r.status='confirmed') < (SELECT COALESCE(SUM(c2.amount),0) FROM channel_contract c2"
                + "     WHERE c2.opportunity_id=op.id AND c2.tenant_id=op.tenant_id AND c2.deleted=0 AND c2.kind='own' AND c2.status IN ('signed','terminated')))",
                Integer.class, tenant);

        LocalDate weekEnd = week.plusDays(7);
        BigDecimal weekReceipt = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt"
                        + " WHERE tenant_id=? AND deleted=0 AND status='confirmed' AND received_time>=? AND received_time<?",
                BigDecimal.class, tenant, Date.valueOf(week), Date.valueOf(weekEnd));
        BigDecimal weekRepayment = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                        + " WHERE tenant_id=? AND deleted=0 AND repaid_date>=? AND repaid_date<?",
                BigDecimal.class, tenant, Date.valueOf(week), Date.valueOf(weekEnd));
        Integer weekNewContract = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE tenant_id=? AND deleted=0"
                        + " AND kind='own' AND status IN ('signed','terminated') AND signed_date>=? AND signed_date<?",
                Integer.class, tenant, Date.valueOf(week), Date.valueOf(weekEnd));

        ChannelWeeklyReportRespVO vo = new ChannelWeeklyReportRespVO();
        vo.setStatWeek(week);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(contract.subtract(received).max(BigDecimal.ZERO));
        vo.setOutstandingAmount(outstanding);
        vo.setUnsignedCount(unsigned == null ? 0 : unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived == null ? 0 : signedNotReceived);
        vo.setWeekReceiptAmount(weekReceipt == null ? BigDecimal.ZERO : weekReceipt);
        vo.setWeekRepaymentAmount(weekRepayment == null ? BigDecimal.ZERO : weekRepayment);
        vo.setWeekNewContractCount(weekNewContract == null ? 0 : weekNewContract);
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
                        + "week_new_contract_count,risk_summary,report_text,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE contract_amount=VALUES(contract_amount),received_amount=VALUES(received_amount),"
                        + "unreceived_amount=VALUES(unreceived_amount),outstanding_amount=VALUES(outstanding_amount),"
                        + "unsigned_count=VALUES(unsigned_count),signed_not_received_count=VALUES(signed_not_received_count),"
                        + "week_receipt_amount=VALUES(week_receipt_amount),week_repayment_amount=VALUES(week_repayment_amount),"
                        + "week_new_contract_count=VALUES(week_new_contract_count),risk_summary=VALUES(risk_summary),"
                        + "report_text=VALUES(report_text),updater=VALUES(updater)",
                Date.valueOf(vo.getStatWeek()), vo.getContractAmount(), vo.getReceivedAmount(), vo.getUnreceivedAmount(),
                vo.getOutstandingAmount(), vo.getUnsignedCount(), vo.getSignedNotReceivedCount(), vo.getWeekReceiptAmount(),
                vo.getWeekRepaymentAmount(), vo.getWeekNewContractCount(), vo.getRiskSummary(), vo.getReportText(),
                "system", "system", tenant);
    }

    private static ChannelWeeklyReportRespVO map(Date statWeek, BigDecimal contract, BigDecimal received, BigDecimal unreceived,
                                                 BigDecimal outstanding, int unsigned, int signedNotReceived, BigDecimal weekReceipt,
                                                 BigDecimal weekRepayment, int weekNewContract, String risk, String report) {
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
        vo.setRiskSummary(risk);
        vo.setReportText(report);
        return vo;
    }

    private static LocalDate currentWeekStart() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
