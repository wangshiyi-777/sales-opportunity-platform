package com.company.sales.module.channel.service.paymentterm;

import com.company.sales.module.channel.controller.admin.paymentterm.vo.PaymentTermAnalysisRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 付款条款对比（第 52 条）：统计不同付款条款下的回款速度。
 *
 * <p>若 {@code channel_contract} 存在付款条款列（payment_terms/payment_term/terms）则按其分组；
 * 当前表结构没有该列，退化为按本方合同应收计划期数分桶（未排应收、一次性付清、两期、三期及以上），
 * 并给出每桶的平均回款天数 = avg(到账时间 − 合同签约日期)。
 */
@Service
public class ChannelPaymentTermService {

    private static final String[] ORDER = {"none", "one", "two", "multi"};
    private static final Map<String, String> LABELS = Map.of(
            "none", "未排应收", "one", "一次性付清", "two", "两期分期", "multi", "三期及以上");
    private static final List<String> TERM_COLUMNS = List.of("payment_terms", "payment_term", "terms");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<PaymentTermAnalysisRespVO> analysis() {
        businessGuard.requirePermission("channel:payment-term:query");
        Long tenant = ChannelTenantContext.tenantId();
        String termsColumn = detectTermsColumn();
        if (termsColumn != null) {
            return byTerms(tenant, termsColumn);
        }
        return byPlanCount(tenant);
    }

    /** 检测 channel_contract 是否存在付款条款列（白名单，避免 SQL 注入） */
    private String detectTermsColumn() {
        List<String> columns = jdbcTemplate.queryForList("SELECT column_name FROM information_schema.columns"
                + " WHERE table_schema=DATABASE() AND table_name='channel_contract'", String.class);
        return TERM_COLUMNS.stream().filter(columns::contains).findFirst().orElse(null);
    }

    /** 按付款条款列分组 */
    private List<PaymentTermAnalysisRespVO> byTerms(Long tenant, String termsColumn) {
        String sql = "SELECT c." + termsColumn + " AS terms, c.amount," + planCountSelect() + avgTermSelect() + avgDaysSelect()
                + " FROM channel_contract c WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED;
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant)) {
            Object raw = row.get("terms");
            String key = raw == null || raw.toString().isBlank() ? "未填写" : raw.toString().trim();
            accumulate(buckets.computeIfAbsent(key, k -> new Bucket()), row);
        }
        List<PaymentTermAnalysisRespVO> result = new ArrayList<>();
        buckets.forEach((key, bucket) -> result.add(vo(key, key, bucket)));
        result.sort((a, b) -> nullSafeDays(b.getAvgCollectionDays()).compareTo(nullSafeDays(a.getAvgCollectionDays())));
        return result;
    }

    /** 无付款条款列时，按应收计划期数分桶 */
    private List<PaymentTermAnalysisRespVO> byPlanCount(Long tenant) {
        String sql = "SELECT c.id, c.amount," + planCountSelect() + avgTermSelect() + avgDaysSelect()
                + " FROM channel_contract c WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED;
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        for (String key : ORDER) {
            buckets.put(key, new Bucket());
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant)) {
            int planCount = row.get("plan_count") == null ? 0 : ((Number) row.get("plan_count")).intValue();
            String key = planCount <= 0 ? "none" : planCount == 1 ? "one" : planCount == 2 ? "two" : "multi";
            accumulate(buckets.get(key), row);
        }
        List<PaymentTermAnalysisRespVO> result = new ArrayList<>();
        for (String key : ORDER) {
            result.add(vo(key, LABELS.get(key), buckets.get(key)));
        }
        return result;
    }

    private static String planCountSelect() {
        return " (SELECT COUNT(*) FROM channel_receivable_plan rp WHERE rp.contract_id=c.id AND rp.tenant_id=c.tenant_id"
                + "   AND rp.deleted=0 AND rp.status='active') AS plan_count,";
    }

    private static String avgTermSelect() {
        return " (SELECT AVG(rp.payment_term_days) FROM channel_receivable_plan rp WHERE rp.contract_id=c.id"
                + "   AND rp.tenant_id=c.tenant_id AND rp.deleted=0 AND rp.payment_term_days IS NOT NULL) AS avg_term_days,";
    }

    /**
     * 回款天数 = 到账时间 − 签约日期。
     *
     * <p>以前取 {@code r.opportunity_id=c.opportunity_id}：一单有多份本方合同时，别的合同的到账也被算进来，
     * 平均天数会被签得早的那份拉长（甚至出现负数）。只取「核销到本合同期次」的到账，
     * 与应收计划、核销记录同一口径。
     */
    private static String avgDaysSelect() {
        return " (SELECT AVG(DATEDIFF(r.received_time, c.signed_date)) FROM channel_receipt r"
                + "   JOIN channel_receipt_allocation a ON a.receipt_id=r.id AND a.tenant_id=r.tenant_id AND a.deleted=0"
                + "   JOIN channel_receivable_plan p ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id AND p.deleted=0"
                + "   WHERE p.contract_id=c.id AND r.tenant_id=c.tenant_id AND r.deleted=0"
                + "   AND r.status='confirmed' AND c.signed_date IS NOT NULL) AS avg_days";
    }

    private static void accumulate(Bucket bucket, Map<String, Object> row) {
        bucket.contractCount++;
        bucket.planCount += row.get("plan_count") == null ? 0 : ((Number) row.get("plan_count")).intValue();
        bucket.amount = bucket.amount.add(zero(decimal(row.get("amount"))));
        BigDecimal termDays = decimal(row.get("avg_term_days"));
        if (termDays != null) {
            bucket.termSum = bucket.termSum.add(termDays);
            bucket.termCount++;
        }
        BigDecimal days = decimal(row.get("avg_days"));
        if (days != null) {
            bucket.daySum = bucket.daySum.add(days);
            bucket.dayCount++;
        }
    }

    private static PaymentTermAnalysisRespVO vo(String bucket, String label, Bucket value) {
        PaymentTermAnalysisRespVO vo = new PaymentTermAnalysisRespVO();
        vo.setBucket(bucket);
        vo.setLabel(label);
        vo.setContractCount(value.contractCount);
        vo.setPlanCount(value.planCount);
        vo.setAmount(value.amount);
        vo.setAvgCollectionDays(average(value.daySum, value.dayCount));
        vo.setAvgPaymentTermDays(average(value.termSum, value.termCount));
        return vo;
    }

    private static BigDecimal nullSafeDays(BigDecimal value) {
        return value == null ? BigDecimal.valueOf(-1) : value;
    }

    private static BigDecimal average(BigDecimal sum, int count) {
        return count == 0 ? null : sum.divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP);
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

    private static final class Bucket {
        private int contractCount;
        private int planCount;
        private BigDecimal amount = BigDecimal.ZERO;
        private BigDecimal daySum = BigDecimal.ZERO;
        private int dayCount;
        private BigDecimal termSum = BigDecimal.ZERO;
        private int termCount;
    }
}
