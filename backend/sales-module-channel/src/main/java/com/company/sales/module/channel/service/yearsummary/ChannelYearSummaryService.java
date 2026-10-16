package com.company.sales.module.channel.service.yearsummary;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.yearsummary.vo.YearSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 年终总结（第 42 条）：一键生成年度总结，包含签约数/额、回款额、新增渠道、追回欠款额、风险项。
 */
@Service
public class ChannelYearSummaryService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public YearSummaryRespVO get(Integer year) {
        businessGuard.requirePermission("channel:year-summary:query");
        if (year == null || year < 2000 || year > 2100) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year + 1, 1, 1);

        YearSummaryRespVO vo = new YearSummaryRespVO();
        vo.setYear(year);
        Integer contractCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract"
                + " WHERE tenant_id=? AND deleted=0 AND kind='own' AND " + ChannelAmountSql.SIGNED
                + " AND signed_date>=? AND signed_date<?", Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal contractAmount = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(" + ChannelAmountSql.EFFECTIVE_AMOUNT + "),0)"
                + " FROM channel_contract c WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED
                + " AND c.signed_date>=? AND c.signed_date<?", BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt"
                + " WHERE tenant_id=? AND deleted=0 AND status='confirmed' AND received_time>=? AND received_time<?",
                BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        Integer newChannels = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party"
                + " WHERE tenant_id=? AND deleted=0 AND create_time>=? AND create_time<?",
                Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal recovered = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0 AND repaid_date>=? AND repaid_date<?",
                BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        Integer unsigned = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won' AND op.closed_time>=? AND op.closed_time<?"
                + " AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated'))",
                Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));
        Integer signedNotReceived = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.closed_time>=? AND op.closed_time<?"
                + " AND EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                + "   AND (SELECT COALESCE(SUM(r.amount),0) FROM channel_receipt r WHERE r.opportunity_id=op.id"
                + "     AND r.tenant_id=op.tenant_id AND r.deleted=0 AND r.status='confirmed')"
                + "     < (SELECT COALESCE(SUM(c2.amount),0) FROM channel_contract c2 WHERE c2.opportunity_id=op.id"
                + "       AND c2.tenant_id=op.tenant_id AND c2.deleted=0 AND c2.kind='own' AND c2.status IN ('signed','terminated')))",
                Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));

        BigDecimal owed = BigDecimal.ZERO;
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                owed = owed.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                owed = owed.add(project.getCollectionGap());
            }
        }
        BigDecimal totalRepaid = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0", BigDecimal.class, tenant);

        vo.setContractCount(contractCount == null ? 0 : contractCount);
        vo.setContractAmount(zero(contractAmount));
        vo.setReceivedAmount(zero(received));
        vo.setNewChannelCount(newChannels == null ? 0 : newChannels);
        vo.setRecoveredDebtAmount(zero(recovered));
        vo.setUnsignedCount(unsigned == null ? 0 : unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived == null ? 0 : signedNotReceived);
        vo.setOutstandingAmount(owed.subtract(zero(totalRepaid)));
        vo.setReportText(reportText(vo));
        return vo;
    }

    private static String reportText(YearSummaryRespVO vo) {
        return "【" + vo.getYear() + " 年终总结】\n"
                + "签约：" + vo.getContractCount() + " 份，金额 " + zero(vo.getContractAmount()).toPlainString() + " 元\n"
                + "回款：" + zero(vo.getReceivedAmount()).toPlainString() + " 元\n"
                + "新增渠道：" + vo.getNewChannelCount() + " 个\n"
                + "追回欠款：" + zero(vo.getRecoveredDebtAmount()).toPlainString() + " 元\n"
                + "风险项：赢单未签 " + vo.getUnsignedCount() + " 个，签了未收 " + vo.getSignedNotReceivedCount()
                + " 个，当前电信欠款 " + zero(vo.getOutstandingAmount()).toPlainString() + " 元";
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
