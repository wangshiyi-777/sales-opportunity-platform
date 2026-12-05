package com.company.sales.module.channel.service.debt;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtForecastRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 回款预测：应收计划未收部分 + 未兑现还款承诺，按月给出计划金额、加权金额与风险项。
 */
@Service
public class ChannelDebtForecastService {

    private static final BigDecimal DEFAULT_FULFILL_RATE = new BigDecimal("0.5");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public DebtForecastRespVO forecast(Integer months, Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        int window = months == null || months < 1 ? 3 : Math.min(months, 12);
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = YearMonth.from(LocalDate.now()).atDay(1);
        LocalDate end = start.plusMonths(window);

        Map<String, DebtForecastRespVO.MonthForecast> buckets = new LinkedHashMap<>();
        for (int i = 0; i < window; i++) {
            String month = start.plusMonths(i).toString().substring(0, 7);
            DebtForecastRespVO.MonthForecast bucket = new DebtForecastRespVO.MonthForecast();
            bucket.setMonth(month);
            bucket.setPlanAmount(BigDecimal.ZERO);
            bucket.setPromiseAmount(BigDecimal.ZERO);
            bucket.setTotalAmount(BigDecimal.ZERO);
            bucket.setWeightedAmount(BigDecimal.ZERO);
            buckets.put(month, bucket);
        }
        List<DebtForecastRespVO.RiskItem> risks = new ArrayList<>();
        Map<Long, BigDecimal> fulfillRates = fulfillRates(tenant);

        BigDecimal planTotal = BigDecimal.ZERO;
        BigDecimal promiseTotal = BigDecimal.ZERO;
        BigDecimal weightedTotal = BigDecimal.ZERO;

        // 应收计划未收部分
        String expectedDue = "COALESCE(rp.due_date, CASE WHEN rp.trigger_type='milestone' THEN"
                + " DATE_ADD(acceptance.planned_date,INTERVAL COALESCE(rp.payment_term_days,0) DAY) END)";
        StringBuilder planSql = new StringBuilder("SELECT rp.id," + expectedDue + " due_date,rp.amount,rp.name,c.opportunity_id,op.name AS opp_name,"
                + " op.primary_channel_party_id,p.name AS party_name,"
                + " (SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a WHERE a.receivable_plan_id=rp.id"
                + "   AND a.tenant_id=rp.tenant_id AND a.deleted=0 AND a.status='active') AS allocated"
                + " FROM channel_receivable_plan rp"
                + " JOIN channel_contract c ON c.id=rp.contract_id AND c.tenant_id=rp.tenant_id"
                + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " LEFT JOIN channel_party p ON p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id"
                + " LEFT JOIN channel_acceptance acceptance ON acceptance.id=rp.acceptance_id AND acceptance.tenant_id=rp.tenant_id AND acceptance.deleted=0"
                + " WHERE rp.tenant_id=? AND rp.deleted=0 AND rp.status='active' AND " + expectedDue + ">=? AND " + expectedDue + "<?");
        List<Object> planArgs = new ArrayList<>(List.of(tenant, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end)));
        if (channelPartyId != null) {
            planSql.append(" AND op.primary_channel_party_id=?");
            planArgs.add(channelPartyId);
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(planSql.toString(), planArgs.toArray())) {
            BigDecimal outstanding = decimal(row.get("amount")).subtract(decimal(row.get("allocated")));
            if (outstanding.signum() <= 0) {
                continue;
            }
            String month = String.valueOf(row.get("due_date")).substring(0, 7);
            DebtForecastRespVO.MonthForecast bucket = buckets.get(month);
            if (bucket == null) {
                continue;
            }
            bucket.setPlanAmount(bucket.getPlanAmount().add(outstanding));
            bucket.setTotalAmount(bucket.getTotalAmount().add(outstanding));
            bucket.setWeightedAmount(bucket.getWeightedAmount().add(outstanding));
            planTotal = planTotal.add(outstanding);
            weightedTotal = weightedTotal.add(outstanding);
            risks.add(risk("plan", row.get("opportunity_id"), (String) row.get("opp_name"), (String) row.get("party_name"),
                    outstanding, date(row.get("due_date")), "应收计划到期"));
        }

        // 未兑现还款承诺
        StringBuilder promiseSql = new StringBuilder("SELECT pr.id,pr.promised_date,pr.amount,pr.fulfilled_amount,pr.contact_name,"
                + " pr.channel_party_id,p.name AS party_name FROM channel_debt_promise pr"
                + " LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial')"
                + " AND pr.promised_date>=? AND pr.promised_date<?");
        List<Object> promiseArgs = new ArrayList<>(List.of(tenant, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end)));
        if (channelPartyId != null) {
            promiseSql.append(" AND pr.channel_party_id=?");
            promiseArgs.add(channelPartyId);
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(promiseSql.toString(), promiseArgs.toArray())) {
            BigDecimal amount = decimal(row.get("amount"));
            BigDecimal fulfilled = decimal(row.get("fulfilled_amount"));
            BigDecimal outstanding = amount.subtract(fulfilled);
            if (outstanding.signum() <= 0) {
                continue;
            }
            String month = String.valueOf(row.get("promised_date")).substring(0, 7);
            DebtForecastRespVO.MonthForecast bucket = buckets.get(month);
            if (bucket == null) {
                continue;
            }
            Long partyId = row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue();
            BigDecimal rate = partyId == null ? DEFAULT_FULFILL_RATE : fulfillRates.getOrDefault(partyId, DEFAULT_FULFILL_RATE);
            BigDecimal weighted = outstanding.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            bucket.setPromiseAmount(bucket.getPromiseAmount().add(outstanding));
            bucket.setTotalAmount(bucket.getTotalAmount().add(outstanding));
            bucket.setWeightedAmount(bucket.getWeightedAmount().add(weighted));
            promiseTotal = promiseTotal.add(outstanding);
            weightedTotal = weightedTotal.add(weighted);
            risks.add(risk("promise", null, (String) row.get("contact_name"), (String) row.get("party_name"),
                    outstanding, date(row.get("promised_date")), "还款承诺待兑现"));
        }

        // 已经到期还在催的（应收计划很早以前就到期、承诺日子早已过）：按日子分进对应月份，
        // 否则它们因为「不在未来窗口里」被整笔丢掉，合计比欠款少一截，还让人以为没这笔钱。
        int overduePlan = overduePlan(tenant, start, channelPartyId, buckets);
        int overduePromise = overduePromise(tenant, start, channelPartyId, buckets);

        risks.sort(Comparator.comparing(DebtForecastRespVO.RiskItem::getAmount).reversed());
        DebtForecastRespVO vo = new DebtForecastRespVO();
        vo.setMonths(window);
        vo.setBuckets(new ArrayList<>(buckets.values()));
        vo.setPlanTotal(planTotal);
        vo.setPromiseTotal(promiseTotal);
        vo.setWeightedTotal(weightedTotal);
        vo.setTopRisks(risks.stream().limit(5).toList());
        vo.setOverduePlanCount(overduePlan);
        vo.setOverduePromiseCount(overduePromise);
        return vo;
    }

    /**
     * 本月 1 号之前就已到期的应收（仍未收清）：按到期月份归入窗口首月。
     * 窗口只有未来几个月时，这类钱原本会被整笔漏掉。
     */
    private int overduePlan(Long tenant, LocalDate start, Long channelPartyId, Map<String, DebtForecastRespVO.MonthForecast> buckets) {
        DebtForecastRespVO.MonthForecast first = buckets.values().iterator().next();
        String expectedDue = "COALESCE(rp.due_date, CASE WHEN rp.trigger_type='milestone' THEN"
                + " DATE_ADD(acceptance.planned_date,INTERVAL COALESCE(rp.payment_term_days,0) DAY) END)";
        StringBuilder sql = new StringBuilder("SELECT " + expectedDue + " due_date,rp.amount,"
                + " (SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a WHERE a.receivable_plan_id=rp.id"
                + "   AND a.tenant_id=rp.tenant_id AND a.deleted=0 AND a.status='active') AS allocated"
                + " FROM channel_receivable_plan rp"
                + " JOIN channel_contract c ON c.id=rp.contract_id AND c.tenant_id=rp.tenant_id"
                + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " LEFT JOIN channel_acceptance acceptance ON acceptance.id=rp.acceptance_id AND acceptance.tenant_id=rp.tenant_id AND acceptance.deleted=0"
                + " WHERE rp.tenant_id=? AND rp.deleted=0 AND rp.status='active' AND " + expectedDue + "< ?");
        List<Object> args = new ArrayList<>(List.of(tenant, java.sql.Date.valueOf(start)));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        int count = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            BigDecimal outstanding = decimal(row.get("amount")).subtract(decimal(row.get("allocated")));
            if (outstanding.signum() <= 0) {
                continue;
            }
            count++;
            first.setPlanAmount(first.getPlanAmount().add(outstanding));
            first.setTotalAmount(first.getTotalAmount().add(outstanding));
            first.setWeightedAmount(first.getWeightedAmount().add(outstanding));
        }
        return count;
    }

    /** 承诺日已过仍未兑现的还款承诺：同样按「本月」归入窗口首月 */
    private int overduePromise(Long tenant, LocalDate start, Long channelPartyId, Map<String, DebtForecastRespVO.MonthForecast> buckets) {
        DebtForecastRespVO.MonthForecast first = buckets.values().iterator().next();
        StringBuilder sql = new StringBuilder("SELECT pr.channel_party_id,pr.amount,pr.fulfilled_amount FROM channel_debt_promise pr"
                + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial') AND pr.promised_date < ?");
        List<Object> args = new ArrayList<>(List.of(tenant, java.sql.Date.valueOf(start)));
        if (channelPartyId != null) {
            sql.append(" AND pr.channel_party_id=?");
            args.add(channelPartyId);
        }
        Map<Long, BigDecimal> rates = fulfillRates(tenant);
        int count = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            BigDecimal outstanding = decimal(row.get("amount")).subtract(decimal(row.get("fulfilled_amount")));
            if (outstanding.signum() <= 0) {
                continue;
            }
            count++;
            Long partyId = row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue();
            BigDecimal rate = partyId == null ? DEFAULT_FULFILL_RATE : rates.getOrDefault(partyId, DEFAULT_FULFILL_RATE);
            first.setPromiseAmount(first.getPromiseAmount().add(outstanding));
            first.setTotalAmount(first.getTotalAmount().add(outstanding));
            first.setWeightedAmount(first.getWeightedAmount().add(outstanding.multiply(rate).setScale(2, RoundingMode.HALF_UP)));
        }
        return count;
    }

    private Map<Long, BigDecimal> fulfillRates(Long tenant) {
        Map<Long, BigDecimal> rates = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT channel_party_id, promise_fulfill_rate FROM channel_party_profile"
                + " WHERE tenant_id=? AND deleted=0 AND promise_fulfill_rate IS NOT NULL"
                + " ORDER BY stat_date DESC", tenant)) {
            Long key = ((Number) row.get("channel_party_id")).longValue();
            rates.putIfAbsent(key, decimal(row.get("promise_fulfill_rate")));
        }
        return rates;
    }

    private static DebtForecastRespVO.RiskItem risk(String source, Object opportunityId, String opportunityName,
                                                    String channelName, BigDecimal amount, LocalDate dueDate, String reason) {
        DebtForecastRespVO.RiskItem item = new DebtForecastRespVO.RiskItem();
        item.setSource(source);
        item.setOpportunityId(opportunityId == null ? null : ((Number) opportunityId).longValue());
        item.setOpportunityName(opportunityName);
        item.setChannelName(channelName);
        item.setAmount(amount);
        item.setDueDate(dueDate);
        item.setReason(reason);
        return item;
    }

    private static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        return LocalDate.parse(value.toString().substring(0, 10));
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
