package com.company.sales.module.channel.service.readonly;

import com.company.sales.module.channel.controller.admin.readonly.vo.ReadonlySummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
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

    public ReadonlySummaryRespVO summary() {
        businessGuard.requirePermission("channel:debt:query");
        Long tenant = ChannelTenantContext.tenantId();
        String signedContract = "EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String quoteCost = "(SELECT q.our_cost_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String quoteAgreed = "(SELECT q.channel_settlement_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String sql = "SELECT op.cost_price, op.agreed_price, " + quoteCost + " AS quote_cost, " + quoteAgreed + " AS quote_agreed,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " (SELECT SUM(" + CONTRACT_RECEIVED + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS received_amount,"
                + " (SELECT COALESCE(SUM(f.amount),0) FROM channel_collection_fee f WHERE f.opportunity_id=op.id AND f.tenant_id=op.tenant_id"
                + "   AND f.deleted=0 AND f.deduct_mode='contract') AS contract_fee"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost' AND op.debt_exempt=0"
                + " AND (op.stage='won' OR " + signedContract + ")";

        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        BigDecimal owed = BigDecimal.ZERO;
        int projectCount = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant)) {
            BigDecimal cost = decimal(row.get("cost_price"));
            if (cost == null) {
                cost = decimal(row.get("quote_cost"));
            }
            BigDecimal agreed = decimal(row.get("agreed_price"));
            if (agreed == null) {
                agreed = decimal(row.get("quote_agreed"));
            }
            BigDecimal contractAmount = decimal(row.get("contract_amount"));
            BigDecimal receivedAmount = decimal(row.get("received_amount"));
            BigDecimal contractFee = zero(decimal(row.get("contract_fee")));
            if (contractAmount != null) {
                contract = contract.add(contractAmount);
            }
            if (receivedAmount != null) {
                received = received.add(receivedAmount);
            }
            if (cost != null && agreed != null) {
                BigDecimal gap = cost.subtract(agreed);
                if (gap.signum() > 0) {
                    owed = owed.add(gap);
                }
            }
            if (agreed != null && contractAmount != null) {
                BigDecimal gap = agreed.subtract(contractAmount).subtract(contractFee);
                if (gap.signum() > 0) {
                    owed = owed.add(gap);
                }
            }
            projectCount++;
        }
        BigDecimal repaid = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0", BigDecimal.class, tenant);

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

        ReadonlySummaryRespVO vo = new ReadonlySummaryRespVO();
        vo.setUnsignedCount(unsigned == null ? 0 : unsigned);
        vo.setSignedNotReceivedCount(signedNotReceived == null ? 0 : signedNotReceived);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(contract.subtract(received).max(BigDecimal.ZERO));
        vo.setOwedAmount(owed);
        vo.setRepaidAmount(repaid == null ? BigDecimal.ZERO : repaid);
        vo.setOutstandingAmount(owed.subtract(repaid == null ? BigDecimal.ZERO : repaid));
        vo.setProjectCount(projectCount);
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
