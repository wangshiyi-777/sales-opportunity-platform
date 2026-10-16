package com.company.sales.module.channel.service.costcalibration;

import com.company.sales.module.channel.controller.admin.costcalibration.vo.CostCalibrationItemVO;
import com.company.sales.module.channel.controller.admin.costcalibration.vo.CostCalibrationRespVO;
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

/**
 * 成本价校准（路线图 34）：对比报价成本价与实际成本，统计偏差。
 *
 * <p>报价成本价优先取商机 cost_price，未填时取最新已确认报价的我方成本；
 * 实际成本取 channel_project_cost 合计。偏差 = 实际 − 报价，偏差率 = 偏差 ÷ 报价。
 */
@Service
public class ChannelCostCalibrationService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public CostCalibrationRespVO calibrate(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        Long tenant = ChannelTenantContext.tenantId();

        CostCalibrationRespVO result = new CostCalibrationRespVO();
        result.setChannelPartyId(channelPartyId);
        if (channelPartyId != null) {
            List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    String.class, channelPartyId, tenant);
            result.setChannelName(names.isEmpty() ? null : names.get(0));
        }

        StringBuilder sql = new StringBuilder("SELECT op.id, op.name, op.cost_price,"
                + " (SELECT q.our_cost_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + "   AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1) AS quote_cost,"
                + " (SELECT COALESCE(SUM(pc.amount),0) FROM channel_project_cost pc WHERE pc.opportunity_id=op.id"
                + "   AND pc.tenant_id=op.tenant_id AND pc.deleted=0) AS actual_cost"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND EXISTS (SELECT 1 FROM channel_project_cost pc WHERE pc.opportunity_id=op.id"
                + "   AND pc.tenant_id=op.tenant_id AND pc.deleted=0)");
        List<Object> args = new ArrayList<>(List.of(tenant));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY op.id DESC");

        List<CostCalibrationItemVO> items = new ArrayList<>();
        BigDecimal totalQuoted = BigDecimal.ZERO;
        BigDecimal totalActual = BigDecimal.ZERO;
        BigDecimal rateSum = BigDecimal.ZERO;
        int rateCount = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            CostCalibrationItemVO item = new CostCalibrationItemVO();
            item.setOpportunityId(((Number) row.get("id")).longValue());
            item.setOpportunityName((String) row.get("name"));
            BigDecimal oppCost = decimal(row.get("cost_price"));
            BigDecimal quoteCost = decimal(row.get("quote_cost"));
            BigDecimal quoted = oppCost != null ? oppCost : quoteCost;
            item.setQuotedCost(quoted);
            item.setQuotedCostSource(oppCost != null ? "opportunity" : (quoteCost != null ? "quote" : null));
            BigDecimal actual = decimal(row.get("actual_cost"));
            item.setActualCost(actual == null ? BigDecimal.ZERO : actual);
            if (quoted != null) {
                item.setDeviation(item.getActualCost().subtract(quoted));
                if (quoted.signum() > 0) {
                    BigDecimal rate = item.getDeviation().divide(quoted, 4, RoundingMode.HALF_UP);
                    item.setDeviationRate(rate);
                    rateSum = rateSum.add(rate);
                    rateCount++;
                }
                totalQuoted = totalQuoted.add(quoted);
            }
            totalActual = totalActual.add(item.getActualCost());
            items.add(item);
        }
        result.setItems(items);
        result.setSampleCount(items.size());
        result.setTotalQuoted(totalQuoted);
        result.setTotalActual(totalActual);
        result.setAvgDeviationRate(rateCount == 0 ? null : rateSum.divide(BigDecimal.valueOf(rateCount), 4, RoundingMode.HALF_UP));
        return result;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }
}
