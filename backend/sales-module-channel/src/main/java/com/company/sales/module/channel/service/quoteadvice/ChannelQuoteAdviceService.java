package com.company.sales.module.channel.service.quoteadvice;

import com.company.sales.module.channel.controller.admin.quoteadvice.vo.QuoteAdviceRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;
import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 报价建议（路线图 15）：按同渠道历史成交的压价幅度，倒推当前商机的建议报价。
 *
 * <p>压价幅度 =（成本价 − 本方合同价）÷ 成本价，样本取该渠道已签本方合同的历史商机。
 */
@Service
public class ChannelQuoteAdviceService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public QuoteAdviceRespVO advice(Long opportunityId) {
        businessGuard.requirePermission("channel:finance:presales");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();

        List<Map<String, Object>> opportunities = jdbcTemplate.queryForList(
                "SELECT op.id, op.name, op.cost_price, op.agreed_price, op.primary_channel_party_id,"
                        + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name"
                        + " FROM channel_opportunity op WHERE op.id=? AND op.tenant_id=? AND op.deleted=0",
                opportunityId, tenant);
        if (opportunities.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> opportunity = opportunities.get(0);

        QuoteAdviceRespVO vo = new QuoteAdviceRespVO();
        vo.setOpportunityId(opportunityId);
        vo.setOpportunityName((String) opportunity.get("name"));
        vo.setChannelPartyId(longValue(opportunity.get("primary_channel_party_id")));
        vo.setChannelName((String) opportunity.get("channel_name"));
        BigDecimal cost = decimal(opportunity.get("cost_price"));
        BigDecimal agreed = decimal(opportunity.get("agreed_price"));
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            vo.setNotes("历史报价建议需由管理总控查看");
            return vo;
        }
        vo.setCostPrice(cost);
        vo.setAgreedPrice(agreed);

        StringBuilder sql = new StringBuilder("SELECT op.id, op.cost_price,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.id<>?"
                + " AND op.cost_price IS NOT NULL AND op.cost_price>0"
                // 历史报价要用自己看得见的历史：别人负责的商机成本价不能拿来当参考
                + " AND " + businessGuard.visibility("op", false));
        List<Object> args = new ArrayList<>(List.of(tenant, opportunityId));
        if (vo.getChannelPartyId() != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(vo.getChannelPartyId());
        }
        List<Map<String, Object>> history = jdbcTemplate.queryForList(sql.toString(), args.toArray());

        BigDecimal cutSum = BigDecimal.ZERO;
        BigDecimal minCut = null;
        BigDecimal maxCut = null;
        int count = 0;
        for (Map<String, Object> row : history) {
            BigDecimal contract = decimal(row.get("contract_amount"));
            if (contract == null) {
                continue;
            }
            BigDecimal historicalCost = decimal(row.get("cost_price"));
            if (historicalCost == null || historicalCost.signum() <= 0) {
                continue;
            }
            BigDecimal cut = historicalCost.subtract(contract).divide(historicalCost, 6, RoundingMode.HALF_UP);
            cutSum = cutSum.add(cut);
            minCut = minCut == null || cut.compareTo(minCut) < 0 ? cut : minCut;
            maxCut = maxCut == null || cut.compareTo(maxCut) > 0 ? cut : maxCut;
            count++;
        }
        vo.setSampleCount(count);

        BigDecimal base = cost != null ? cost : agreed;
        if (count > 0 && base != null) {
            BigDecimal avgCut = cutSum.divide(BigDecimal.valueOf(count), 4, RoundingMode.HALF_UP);
            vo.setAvgCutRate(avgCut);
            vo.setSuggestedPrice(scale(base.multiply(BigDecimal.ONE.subtract(avgCut))));
            vo.setSuggestedLow(scale(base.multiply(BigDecimal.ONE.subtract(maxCut))));
            vo.setSuggestedHigh(scale(base.multiply(BigDecimal.ONE.subtract(minCut))));
            vo.setNotes("基于该渠道 " + count + " 个历史成交项目，平均压价幅度 "
                    + avgCut.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP) + "%。建议报价区间为历史压价幅度的上下限。");
        } else if (base != null) {
            vo.setSuggestedPrice(scale(base));
            vo.setSuggestedLow(scale(base));
            vo.setSuggestedHigh(scale(base));
            vo.setNotes("该渠道暂无可用的历史成交样本，先以成本价作为建议报价，成交后样本会自动积累。");
        } else {
            vo.setNotes("该商机未填写成本价与约定价，无法给出报价建议。");
        }
        return vo;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }

    private static Long longValue(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }
}
