package com.company.sales.module.channel.service.readonly;

import com.company.sales.module.channel.controller.admin.readonly.vo.ReadonlySummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.metrics.ChannelBossMetricsService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;

/**
 * 老板只读视图（第 22 条）：四个数（签了未签、签了未收、合同/已收/未收）与电信欠我们。
 * 自算 SQL，不调用欠款服务。
 */
@Service
public class ChannelReadonlyViewService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelBossMetricsService metricsService;

    public ReadonlySummaryRespVO summary() {
        businessGuard.requirePermission("channel:debt:query");
        // 与看板、周报同一套算法
        ChannelBossMetricsService.BossMetrics now = metricsService.current();
        ReadonlySummaryRespVO vo = new ReadonlySummaryRespVO();
        vo.setUnsignedCount(now.getWonNotSignedCount());
        vo.setSignedNotReceivedCount(now.getSignedNotReceivedCount());
        vo.setContractAmount(now.getContractAmount());
        vo.setReceivedAmount(now.getReceivedAmount());
        vo.setUnreceivedAmount(now.getUnreceivedAmount());
        vo.setOwedAmount(now.getOwedAmount());
        vo.setRepaidAmount(now.getRepaidAmount());
        vo.setOutstandingAmount(now.getOutstandingAmount());
        vo.setProjectCount(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND op.stage<>'lost' AND op.debt_exempt=0 AND (op.stage='won' OR EXISTS (SELECT 1 FROM channel_contract c"
                + " WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + "))",
                Integer.class, ChannelTenantContext.tenantId()));
        vo.setAsOfDate(LocalDate.now());
        return vo;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
