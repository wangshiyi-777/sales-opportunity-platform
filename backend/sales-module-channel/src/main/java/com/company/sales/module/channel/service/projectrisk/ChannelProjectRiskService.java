package com.company.sales.module.channel.service.projectrisk;

import com.company.sales.module.channel.controller.admin.projectrisk.vo.ProjectRiskRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;

/**
 * 项目风险评分（路线图 39）：按停留天数、欠款金额、承诺兑现率、渠道画像加权，返回高风险项目。
 *
 * <p>加权口径（分项归一化到 0-1，越高越危险）：
 * 停留天数（0.35）、欠款金额（0.35）、承诺兑现率越低越危险（0.15）、渠道画像（0.15）。
 */
@Service
public class ChannelProjectRiskService {

    private static final int DEFAULT_TOP = 10;
    private static final int MAX_TOP = 50;
    private static final double STALE_CAP_DAYS = 90;
    private static final double CUT_CAP = 0.30;
    private static final double DAYS_CAP = 180;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public List<ProjectRiskRespVO> list(Integer topN) {
        businessGuard.requirePermission("channel:debt:query");
        int limit = topN == null || topN <= 0 ? DEFAULT_TOP : Math.min(topN, MAX_TOP);
        List<ProjectRiskRespVO> result = scoreAll();
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }

    /** 单个项目的风险分（商机详情里显示）；已丢单、豁免或不可见的项目返回 null */
    public ProjectRiskRespVO get(Long opportunityId) {
        businessGuard.requirePermission("channel:debt:query");
        return scoreAll().stream().filter(vo -> vo.getOpportunityId().equals(opportunityId)).findFirst().orElse(null);
    }

    /** 全量风险分（商机列表洞察使用）：一次算出所有可见项目，避免逐行调用 get */
    public List<ProjectRiskRespVO> listAll() {
        businessGuard.requirePermission("channel:debt:query");
        return scoreAll();
    }

    /** 给所有可见项目打分，按分数从高到低 */
    private List<ProjectRiskRespVO> scoreAll() {
        Long tenant = ChannelTenantContext.tenantId();

        String sql = "SELECT op.id, op.name, op.stage, op.primary_channel_party_id, op.cost_price, op.agreed_price,"
                + " op.closed_time, op.last_follow_up_time, op.create_time,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " (SELECT MAX(f.occurred_time) FROM channel_follow_up f WHERE f.opportunity_id=op.id"
                + "   AND f.tenant_id=op.tenant_id AND f.deleted=0) AS last_follow_up,"
                + " (SELECT MAX(e.occurred_time) FROM channel_event e WHERE e.opportunity_id=op.id"
                + "   AND e.tenant_id=op.tenant_id AND e.deleted=0) AS last_event"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost'"
                + " AND op.debt_exempt=0 AND " + businessGuard.visibility("op", false);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, tenant);
        Map<Long, Map<String, Object>> profiles = profileMap(tenant);

        // 项目欠款直接用电信欠款页的明细（含报价兜底、合同调整、通道费），不再自己拿三价相减
        Map<Long, BigDecimal> debtGap = new HashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            debtGap.put(project.getOpportunityId(), positive(project.getCostGap()).add(positive(project.getCollectionGap())));
        }
        Map<Long, BigDecimal> owedMap = new HashMap<>();
        BigDecimal maxOwed = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            BigDecimal owed = debtGap.getOrDefault(((Number) row.get("id")).longValue(), BigDecimal.ZERO);
            owedMap.put(((Number) row.get("id")).longValue(), owed);
            if (owed.compareTo(maxOwed) > 0) {
                maxOwed = owed;
            }
        }

        List<ProjectRiskRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long opportunityId = ((Number) row.get("id")).longValue();
            BigDecimal owed = owedMap.get(opportunityId);
            int staleDays = staleDays(row);
            Long channelPartyId = row.get("primary_channel_party_id") == null ? null
                    : ((Number) row.get("primary_channel_party_id")).longValue();
            Map<String, Object> profile = channelPartyId == null ? null : profiles.get(channelPartyId);
            BigDecimal avgCut = profile == null ? null : decimal(profile.get("avg_price_cut"));
            Integer collectionDays = profile == null || profile.get("avg_collection_days") == null ? null
                    : ((Number) profile.get("avg_collection_days")).intValue();
            BigDecimal fulfill = profile == null ? null : decimal(profile.get("promise_fulfill_rate"));

            double staleRisk = clamp(staleDays / STALE_CAP_DAYS);
            double amountRisk = maxOwed.signum() > 0 ? clamp(owed.doubleValue() / maxOwed.doubleValue()) : 0;
            double promiseRisk = fulfill == null ? 0.5 : clamp(1 - fulfill.doubleValue());
            double cutPart = avgCut == null ? 0.3 : clamp(avgCut.doubleValue() / CUT_CAP);
            double daysPart = collectionDays == null ? 0.3 : clamp(collectionDays / DAYS_CAP);
            double profileRisk = 0.5 * cutPart + 0.5 * daysPart;
            double score = (0.35 * staleRisk + 0.35 * amountRisk + 0.15 * promiseRisk + 0.15 * profileRisk) * 100;

            ProjectRiskRespVO vo = new ProjectRiskRespVO();
            vo.setOpportunityId(opportunityId);
            vo.setOpportunityName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setChannelPartyId(channelPartyId);
            vo.setChannelName((String) row.get("channel_name"));
            vo.setScore(BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP));
            vo.setLevel(score >= 70 ? "high" : (score >= 45 ? "medium" : "low"));
            vo.setStaleDays(staleDays);
            vo.setOwed(owed);
            vo.setPromiseFulfillRate(fulfill);
            vo.setAvgPriceCut(avgCut);
            vo.setAvgCollectionDays(collectionDays);
            vo.setReason(reason(staleDays, owed, fulfill, avgCut));
            result.add(vo);
        }
        result.sort(Comparator.comparing(ProjectRiskRespVO::getScore, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private Map<Long, Map<String, Object>> profileMap(Long tenant) {
        Map<Long, Map<String, Object>> profiles = new HashMap<>();
        String sql = "SELECT p.channel_party_id, p.avg_price_cut, p.avg_collection_days, p.promise_fulfill_rate"
                + " FROM channel_party_profile p WHERE p.tenant_id=? AND p.deleted=0"
                + " AND p.stat_date=(SELECT MAX(p2.stat_date) FROM channel_party_profile p2"
                + "   WHERE p2.tenant_id=p.tenant_id AND p2.deleted=0 AND p2.channel_party_id=p.channel_party_id)";
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant)) {
            profiles.putIfAbsent(((Number) row.get("channel_party_id")).longValue(), row);
        }
        return profiles;
    }

    private static BigDecimal positive(BigDecimal value) {
        return value == null || value.signum() <= 0 ? BigDecimal.ZERO : value;
    }

    private static int staleDays(Map<String, Object> row) {
        LocalDateTime latest = latestTime(row);
        if (latest == null) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(latest.toLocalDate(), LocalDate.now());
        return (int) Math.max(0, days);
    }

    private static LocalDateTime latestTime(Map<String, Object> row) {
        LocalDateTime latest = null;
        for (String key : List.of("closed_time", "last_follow_up_time", "last_follow_up", "last_event", "create_time")) {
            Object value = row.get(key);
            if (value instanceof Timestamp timestamp && (latest == null || timestamp.toLocalDateTime().isAfter(latest))) {
                latest = timestamp.toLocalDateTime();
            }
        }
        return latest;
    }

    private static String reason(int staleDays, BigDecimal owed, BigDecimal fulfill, BigDecimal avgCut) {
        List<String> reasons = new ArrayList<>();
        if (staleDays > 0) {
            reasons.add("停留 " + staleDays + " 天");
        }
        if (owed != null && owed.signum() > 0) {
            reasons.add("欠款 " + owed.stripTrailingZeros().toPlainString() + " 元");
        }
        if (fulfill != null && fulfill.compareTo(new BigDecimal("0.6")) < 0) {
            reasons.add("承诺兑现率仅 " + fulfill.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP) + "%");
        }
        if (avgCut != null && avgCut.compareTo(new BigDecimal("0.15")) >= 0) {
            reasons.add("渠道压价幅度较大");
        }
        return reasons.isEmpty() ? "暂无明显风险信号" : String.join("；", reasons);
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }
}
