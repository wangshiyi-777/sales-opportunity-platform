package com.company.sales.module.channel.service.yearsummary;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.yearsummary.vo.YearSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.metrics.ChannelBossMetricsService;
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
    private ChannelBossMetricsService metricsService;

    public YearSummaryRespVO get(Integer year) {
        businessGuard.requirePermission("channel:year-summary:query");
        // R6-14：年度总结含"当前电信欠款"（summaryAsSystem 全量口径），与欠款页一致要 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        if (year == null || year < 2000 || year > 2100) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year + 1, 1, 1);

        YearSummaryRespVO vo = new YearSummaryRespVO();
        vo.setYear(year);
        // 签约、回款、追欠与风险项都取统一指标，和看板、周报、欠款页一致
        ChannelBossMetricsService.PeriodMetrics yearly = metricsService.period(start, end);
        ChannelBossMetricsService.BossMetrics now = metricsService.current();
        Integer contractCount = yearly.getSignedCount();
        BigDecimal contractAmount = yearly.getSignedAmount();
        BigDecimal received = yearly.getReceiptAmount();
        BigDecimal recovered = yearly.getRepaymentAmount();
        Integer newChannels = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party"
                + " WHERE tenant_id=? AND deleted=0 AND create_time>=? AND create_time<?",
                Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));
        Integer unsigned = now.getWonNotSignedCount();
        Integer signedNotReceived = now.getSignedNotReceivedCount();

        vo.setContractCount(contractCount == null ? 0 : contractCount);
        vo.setContractAmount(zero(contractAmount));
        vo.setReceivedAmount(zero(received));
        vo.setNewChannelCount(newChannels == null ? 0 : newChannels);
        vo.setRecoveredDebtAmount(zero(recovered));
        vo.setUnsignedCount(unsigned == null ? 0 : unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived == null ? 0 : signedNotReceived);
        vo.setOutstandingAmount(now.getOutstandingAmount());
        vo.setReportText(reportText(vo));
        return vo;
    }

    private static String reportText(YearSummaryRespVO vo) {
        return "【" + vo.getYear() + " 年终总结】\n"
                + "签约：" + vo.getContractCount() + " 份，金额 " + zero(vo.getContractAmount()).toPlainString() + " 元\n"
                + "回款：" + zero(vo.getReceivedAmount()).toPlainString() + " 元\n"
                + "新增渠道：" + vo.getNewChannelCount() + " 个\n"
                + "追回欠款：" + zero(vo.getRecoveredDebtAmount()).toPlainString() + " 元\n"
                + "风险项（截至今天）：赢单未签 " + vo.getUnsignedCount() + " 个，签了未收 " + vo.getSignedNotReceivedCount()
                + " 个，当前电信欠款 " + zero(vo.getOutstandingAmount()).toPlainString() + " 元";
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
