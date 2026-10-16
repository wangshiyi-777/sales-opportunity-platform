package com.company.sales.module.channel.service.metrics;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.AGREED_PRICE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;

/**
 * 老板四个数与区间指标的唯一算法。看板、周报、月度复盘、年终总结、年度结账、年度目标、只读视图都从这里取，
 * 不再各写一套 SQL。
 *
 * <p>口径（与 {@link com.company.sales.module.channel.service.amount.ChannelAmountSql}、电信欠款页一致）：
 * <ol>
 *   <li>签了未签：商机已赢单，但没有已签署/已终止的本方合同；金额为约定价（未填取确认报价）。</li>
 *   <li>签了未收：有已签本方合同，且有效合同额（含已确认调整）&gt; 已核销到账，按商机计数。</li>
 *   <li>合同额 = 已签本方合同有效金额；已收 = 这些合同已核销到账；未收 = 合同额 − 已收（不小于 0，含未排计划部分）。</li>
 *   <li>电信还欠 = {@link ChannelDebtService#summaryAsSystem()}，即欠款页「还欠我们」。</li>
 * </ol>
 * 区间指标：签约按签署日期、到账按到账时间（现金进来的时间）、电信还款按还款日期。
 *
 * <p>本服务不做权限校验（定时任务也要用），由调用方的接口负责。数字为全公司口径，不按登录人可见范围裁剪。
 */
@Service
public class ChannelBossMetricsService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelDebtService debtService;

    /** 当前时点的四个数 */
    public BossMetrics current() {
        Long tenant = ChannelTenantContext.tenantId();
        String ownSigned = " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " AND op.deleted=0 WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED;
        String noSignedOwn = "NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";

        BossMetrics vo = new BossMetrics();
        vo.setWonNotSignedCount(intValue("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND op.stage='won' AND " + noSignedOwn, tenant));
        vo.setWonNotSignedAmount(decimal("SELECT COALESCE(SUM(" + AGREED_PRICE + "),0) FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won' AND " + noSignedOwn, tenant));
        vo.setSignedNotReceivedCount(intValue("SELECT COUNT(*) FROM (SELECT c.opportunity_id, SUM(" + EFFECTIVE_AMOUNT + ") AS amt,"
                + " SUM(" + CONTRACT_RECEIVED + ") AS rec" + ownSigned + " GROUP BY c.opportunity_id) t WHERE t.amt > t.rec", tenant));
        vo.setContractAmount(decimal("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0)" + ownSigned, tenant));
        vo.setReceivedAmount(decimal("SELECT COALESCE(SUM(" + CONTRACT_RECEIVED + "),0)" + ownSigned, tenant));
        vo.setUnreceivedAmount(vo.getContractAmount().subtract(vo.getReceivedAmount()).max(BigDecimal.ZERO));

        DebtSummaryRespVO debt = debtService.summaryAsSystem();
        vo.setOutstandingAmount(zero(debt.getOutstandingAmount()));
        vo.setOwedAmount(zero(debt.getOwedAmount()));
        vo.setRepaidAmount(zero(debt.getRepaidAmount()));
        vo.setMissingPriceCount(debt.getMissingCount() == null ? 0 : debt.getMissingCount());
        return vo;
    }

    /**
     * 区间指标 [start, end)。
     *
     * @param ownerUserId    只看某个负责人的商机，可空
     * @param channelPartyId 只看某个主渠道的商机，可空
     */
    public PeriodMetrics period(LocalDate start, LocalDate end, Long ownerUserId, Long channelPartyId) {
        Long tenant = ChannelTenantContext.tenantId();
        List<Object> scopeArgs = new ArrayList<>();
        StringBuilder scope = new StringBuilder();
        if (ownerUserId != null) {
            scope.append(" AND op.owner_user_id=?");
            scopeArgs.add(ownerUserId);
        }
        if (channelPartyId != null) {
            scope.append(" AND op.primary_channel_party_id=?");
            scopeArgs.add(channelPartyId);
        }
        String opJoin = " JOIN channel_opportunity op ON op.id=%s.opportunity_id AND op.tenant_id=%s.tenant_id AND op.deleted=0";

        PeriodMetrics vo = new PeriodMetrics();
        vo.setStart(start);
        vo.setEnd(end);
        String signed = " FROM channel_contract c" + opJoin.formatted("c", "c") + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own'"
                + " AND " + SIGNED + " AND c.signed_date>=? AND c.signed_date<?" + scope;
        vo.setSignedCount(intValue("SELECT COUNT(*)" + signed, args(tenant, start, end, scopeArgs)));
        vo.setSignedAmount(decimal("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0)" + signed, args(tenant, start, end, scopeArgs)));
        vo.setReceiptAmount(decimal("SELECT COALESCE(SUM(r.amount),0) FROM channel_receipt r" + opJoin.formatted("r", "r")
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND r.received_time>=? AND r.received_time<?" + scope,
                args(tenant, start, end, scopeArgs)));
        // 电信还款按登记的渠道归属；按负责人筛选时还款不分人，返回 0 以免误导
        if (ownerUserId == null) {
            vo.setRepaymentAmount(decimal("SELECT COALESCE(SUM(d.amount),0) FROM channel_debt_repayment d WHERE d.tenant_id=? AND d.deleted=0"
                            + " AND d.repaid_date>=? AND d.repaid_date<?" + (channelPartyId == null ? "" : " AND d.channel_party_id=?"),
                    channelPartyId == null ? new Object[]{tenant, Date.valueOf(start), Date.valueOf(end)}
                            : new Object[]{tenant, Date.valueOf(start), Date.valueOf(end), channelPartyId}));
        } else {
            vo.setRepaymentAmount(BigDecimal.ZERO);
        }
        return vo;
    }

    public PeriodMetrics period(LocalDate start, LocalDate end) {
        return period(start, end, null, null);
    }

    private static Object[] args(Long tenant, LocalDate start, LocalDate end, List<Object> scopeArgs) {
        List<Object> all = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        all.addAll(scopeArgs);
        return all.toArray();
    }

    private BigDecimal decimal(String sql, Object... args) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, args);
        return value == null ? BigDecimal.ZERO : value;
    }

    private int intValue(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** 当前时点的四个数 */
    @Data
    public static class BossMetrics {
        /** 1. 电信签了（赢单）、还没跟我们签的商机数 */
        private int wonNotSignedCount;
        /** 1. 上述商机的约定价合计 */
        private BigDecimal wonNotSignedAmount;
        /** 2. 签了还没收完款的商机数 */
        private int signedNotReceivedCount;
        /** 3. 已签本方合同额（含已确认调整） */
        private BigDecimal contractAmount;
        /** 3. 已核销到账 */
        private BigDecimal receivedAmount;
        /** 3. 未收 = 合同额 − 已收 */
        private BigDecimal unreceivedAmount;
        /** 4. 电信还欠我们（与欠款页一致） */
        private BigDecimal outstandingAmount;
        private BigDecimal owedAmount;
        private BigDecimal repaidAmount;
        /** 缺价格、欠款可能少算的项目数 */
        private int missingPriceCount;
    }

    /** 区间指标 */
    @Data
    public static class PeriodMetrics {
        private LocalDate start;
        private LocalDate end;
        private int signedCount;
        private BigDecimal signedAmount;
        /** 区间内确认到账（现金进来） */
        private BigDecimal receiptAmount;
        /** 区间内电信还款 */
        private BigDecimal repaymentAmount;
    }
}
