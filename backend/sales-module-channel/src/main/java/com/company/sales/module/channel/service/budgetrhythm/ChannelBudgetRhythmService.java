package com.company.sales.module.channel.service.budgetrhythm;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.budgetrhythm.vo.BudgetRhythmRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 客户预算节奏（第 49 条）：按最终客户的历史赢单签约月份与最终客户付款月份，
 * 统计 1-12 月各自的笔数与金额，标出旺季。
 */
@Service
public class ChannelBudgetRhythmService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /**
     * @param partyId      最终客户主体编号，可空
     * @param customerName 最终客户名称模糊匹配，可空
     */
    public List<BudgetRhythmRespVO> rhythm(Long partyId, String customerName) {
        businessGuard.requirePermission("channel:budget-rhythm:query");
        Long tenant = ChannelTenantContext.tenantId();
        String name = StrUtil.trimToNull(customerName);

        int[] signCount = new int[13];
        BigDecimal[] signAmount = zeroAmounts();
        List<Object> signArgs = new ArrayList<>();
        signArgs.add(tenant);
        String signSql = "SELECT MONTH(op.closed_time) AS m, COUNT(*) AS cnt,"
                + " COALESCE(SUM(COALESCE(op.agreed_price, op.customer_budget, 0)),0) AS amt"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won'"
                + " AND op.closed_time IS NOT NULL" + endCustomerFilter(partyId, name, signArgs)
                + " GROUP BY MONTH(op.closed_time)";
        for (Map<String, Object> row : jdbcTemplate.queryForList(signSql, signArgs.toArray())) {
            int month = ((Number) row.get("m")).intValue();
            signCount[month] += ((Number) row.get("cnt")).intValue();
            signAmount[month] = signAmount[month].add(decimal(row.get("amt")));
        }

        int[] paymentCount = new int[13];
        BigDecimal[] paymentAmount = zeroAmounts();
        List<Object> payArgs = new ArrayList<>();
        payArgs.add(tenant);
        String paySql = "SELECT MONTH(ecp.pay_date) AS m, COUNT(*) AS cnt, COALESCE(SUM(ecp.amount),0) AS amt"
                + " FROM channel_end_customer_payment ecp"
                + " JOIN channel_opportunity op ON op.id=ecp.opportunity_id AND op.tenant_id=ecp.tenant_id AND op.deleted=0"
                + " WHERE ecp.tenant_id=? AND ecp.deleted=0" + endCustomerFilter(partyId, name, payArgs)
                + " GROUP BY MONTH(ecp.pay_date)";
        for (Map<String, Object> row : jdbcTemplate.queryForList(paySql, payArgs.toArray())) {
            int month = ((Number) row.get("m")).intValue();
            paymentCount[month] += ((Number) row.get("cnt")).intValue();
            paymentAmount[month] = paymentAmount[month].add(decimal(row.get("amt")));
        }

        List<BudgetRhythmRespVO> result = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            BudgetRhythmRespVO vo = new BudgetRhythmRespVO();
            vo.setMonth(month);
            vo.setSignCount(signCount[month]);
            vo.setSignAmount(signAmount[month]);
            vo.setPaymentCount(paymentCount[month]);
            vo.setPaymentAmount(paymentAmount[month]);
            result.add(vo);
        }
        return result;
    }

    /** 最终客户过滤条件，需配合别名 op */
    private static String endCustomerFilter(Long partyId, String name, List<Object> args) {
        StringBuilder sql = new StringBuilder(" AND EXISTS (SELECT 1 FROM channel_opportunity_party ec"
                + " JOIN channel_party cp ON cp.id=ec.party_id AND cp.tenant_id=ec.tenant_id AND cp.deleted=0"
                + " WHERE ec.opportunity_id=op.id AND ec.tenant_id=op.tenant_id AND ec.deleted=0 AND ec.role='end_customer'");
        if (partyId != null) {
            sql.append(" AND ec.party_id=?");
            args.add(partyId);
        }
        if (name != null) {
            sql.append(" AND cp.name LIKE ?");
            args.add("%" + name + "%");
        }
        return sql.append(")").toString();
    }

    private static BigDecimal[] zeroAmounts() {
        BigDecimal[] values = new BigDecimal[13];
        for (int i = 0; i < values.length; i++) {
            values[i] = BigDecimal.ZERO;
        }
        return values;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
