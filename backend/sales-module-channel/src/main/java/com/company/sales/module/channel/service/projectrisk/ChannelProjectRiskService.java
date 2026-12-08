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

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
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
    /** 开发停滞封顶天数、未关闭 blocker 封顶个数 */
    private static final double DEV_STALE_CAP_DAYS = 30;
    private static final double BLOCKER_CAP = 5;

    /** 权重（和 = 1）：停留天数、欠款、承诺兑现、渠道画像、开发停滞、未关闭 blocker */
    private static final double W_STALE = 0.25;
    private static final double W_AMOUNT = 0.30;
    private static final double W_PROMISE = 0.10;
    private static final double W_PROFILE = 0.10;
    private static final double W_DEV_STALE = 0.15;
    private static final double W_BLOCKER = 0.10;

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

    /**
     * E-84：风险登记人工打分（概率 / 影响各 1~5，传 0 或 null 表示清掉人工分、回到自动分）。
     * 与改商机同一条权限 + 本单写可见性；时间线记 who 改成什么。
     */
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public void score(Long opportunityId, Integer probability, Integer impact) {
        businessGuard.requirePermission("channel:opportunity:update");
        businessGuard.lockOpportunity(opportunityId);
        for (Integer value : new Integer[]{probability, impact}) {
            if (value != null && (value < 0 || value > 5)) {
                throw exception(INVALID_CONFIGURATION);
            }
        }
        Integer p = probability == null || probability == 0 ? null : probability;
        Integer i = impact == null || impact == 0 ? null : impact;
        jdbcTemplate.update("UPDATE channel_opportunity SET risk_probability=?, risk_impact=?, updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                p, i, businessGuard.actor().toString(), opportunityId, ChannelTenantContext.tenantId());
        businessGuard.record(opportunityId, "opportunity", opportunityId, "risk_score", null,
                p == null || i == null ? null : java.util.Map.of("probability", p, "impact", i),
                p == null || i == null ? "清掉风险人工打分，回到自动分" : "风险登记：概率 " + p + " × 影响 " + i);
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
                + " op.risk_probability, op.risk_impact,"
                + " op.closed_time, op.last_follow_up_time, op.create_time,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " (SELECT MAX(f.occurred_time) FROM channel_follow_up f WHERE f.opportunity_id=op.id"
                + "   AND f.tenant_id=op.tenant_id AND f.deleted=0) AS last_follow_up,"
                + " (SELECT MAX(e.occurred_time) FROM channel_event e WHERE e.opportunity_id=op.id"
                + "   AND e.tenant_id=op.tenant_id AND e.deleted=0) AS last_event,"
                // 开发停滞天数：交付中的定开项目，距最近一次提交或合并请求更新的天数
                + " (SELECT DATEDIFF(CURRENT_DATE, COALESCE(NULLIF(GREATEST(COALESCE((SELECT MAX(commit.committed_at)"
                + "     FROM channel_dev_commit commit JOIN channel_dev_repository repo ON repo.id=commit.repository_id"
                + "       AND repo.tenant_id=commit.tenant_id WHERE repo.project_id=p.id AND repo.tenant_id=op.tenant_id"
                + "       AND repo.deleted=0 AND commit.tenant_id=op.tenant_id AND commit.deleted=0), '1970-01-01'),"
                + "     COALESCE((SELECT MAX(cr.updated_at) FROM channel_dev_change_request cr"
                + "       JOIN channel_dev_repository repo2 ON repo2.id=cr.repository_id AND repo2.tenant_id=cr.tenant_id"
                + "       WHERE repo2.project_id=p.id AND repo2.tenant_id=op.tenant_id AND repo2.deleted=0"
                + "       AND cr.tenant_id=op.tenant_id AND cr.deleted=0), '1970-01-01')), '1970-01-01'),"
                + "     p.actual_start_date, DATE(p.update_time)))"
                + "   FROM channel_project p WHERE p.opportunity_id=op.id AND p.tenant_id=op.tenant_id AND p.deleted=0"
                + "     AND p.need_dev=b'1' AND p.status='delivering' ORDER BY p.id LIMIT 1) AS dev_stale_days,"
                // 未关闭的 blocker 问题数
                + " (SELECT COUNT(*) FROM channel_ai_review_issue issue WHERE issue.tenant_id=op.tenant_id"
                + "   AND issue.deleted=0 AND issue.severity='blocker' AND issue.status IN ('open','adopted')"
                + "   AND issue.repository_id IN (SELECT repo3.id FROM channel_dev_repository repo3"
                + "     JOIN channel_project p2 ON p2.id=repo3.project_id AND p2.tenant_id=repo3.tenant_id"
                + "     WHERE p2.opportunity_id=op.id AND p2.tenant_id=op.tenant_id AND repo3.deleted=0)) AS open_blockers,"
                // 研发因素是否适用：挂了仓库、且是交付中的定开项目
                + " (SELECT COUNT(*) FROM channel_project p3 JOIN channel_dev_repository repo4 ON repo4.project_id=p3.id"
                + "     AND repo4.tenant_id=p3.tenant_id AND repo4.deleted=0"
                + "   WHERE p3.opportunity_id=op.id AND p3.tenant_id=op.tenant_id AND p3.deleted=0) AS repo_count,"
                + " (SELECT COUNT(*) FROM channel_project p5 WHERE p5.opportunity_id=op.id AND p5.tenant_id=op.tenant_id"
                + "     AND p5.deleted=0 AND p5.need_dev=b'1' AND p5.status='delivering') AS delivering_dev_count"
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
            // 研发因素只对「挂了仓库」的项目适用：没挂仓库不算停滞，也不是「没审出问题」
            int repoCount = row.get("repo_count") == null ? 0 : ((Number) row.get("repo_count")).intValue();
            int deliveringDevCount = row.get("delivering_dev_count") == null ? 0
                    : ((Number) row.get("delivering_dev_count")).intValue();
            boolean devApplicable = repoCount > 0;
            Integer devStaleDays = !devApplicable || deliveringDevCount == 0 || row.get("dev_stale_days") == null ? null
                    : ((Number) row.get("dev_stale_days")).intValue();
            Integer openBlockers = !devApplicable || row.get("open_blockers") == null ? null
                    : ((Number) row.get("open_blockers")).intValue();
            // 不适用的因素不参与计算，按适用因素的权重之和重新归一化，避免非定开项目整体降分
            double weightSum = W_STALE + W_AMOUNT + W_PROMISE + W_PROFILE;
            double weighted = W_STALE * staleRisk + W_AMOUNT * amountRisk + W_PROMISE * promiseRisk + W_PROFILE * profileRisk;
            if (devStaleDays != null) {
                weightSum += W_DEV_STALE;
                weighted += W_DEV_STALE * clamp(devStaleDays / DEV_STALE_CAP_DAYS);
            }
            if (openBlockers != null) {
                weightSum += W_BLOCKER;
                weighted += W_BLOCKER * clamp(openBlockers / BLOCKER_CAP);
            }
            double score = weightSum <= 0 ? 0 : (weighted / weightSum) * 100;

            ProjectRiskRespVO vo = new ProjectRiskRespVO();
            vo.setOpportunityId(opportunityId);
            vo.setOpportunityName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setChannelPartyId(channelPartyId);
            vo.setChannelName((String) row.get("channel_name"));
            // E-84：按「概率 × 影响」（1~5）登记过的，以人工打分为准：分数 = 概率 × 影响 × 4（满分 100，等级同自动分口径）
            Integer probability = row.get("risk_probability") == null ? null : ((Number) row.get("risk_probability")).intValue();
            Integer impact = row.get("risk_impact") == null ? null : ((Number) row.get("risk_impact")).intValue();
            vo.setRiskProbability(probability);
            vo.setRiskImpact(impact);
            if (probability != null && impact != null) {
                score = Math.min(100, probability * impact * 4);
            }
            vo.setScore(BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP));
            vo.setLevel(score >= 70 ? "high" : (score >= 45 ? "medium" : "low"));
            vo.setStaleDays(staleDays);
            vo.setOwed(owed);
            vo.setPromiseFulfillRate(fulfill);
            vo.setAvgPriceCut(avgCut);
            vo.setAvgCollectionDays(collectionDays);
            vo.setDevStaleDays(devStaleDays);
            vo.setOpenBlockers(openBlockers);
            // 交付中的定开项目还没挂仓库：提示去匹配，而不是当成开发停滞
            vo.setDevNeedRepo(deliveringDevCount > 0 && !devApplicable);
            vo.setReason(reason(staleDays, owed, fulfill, avgCut, devStaleDays, openBlockers));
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

    /** 风险原因：把开发侧的两个新因素也写进去 */
    private static String reason(int staleDays, BigDecimal owed, BigDecimal fulfill, BigDecimal avgCut,
                                 Integer devStaleDays, Integer openBlockers) {
        StringBuilder text = new StringBuilder(riskReason(staleDays, owed, fulfill, avgCut));
        if (devStaleDays != null && devStaleDays >= 14) {
            text.append("；开发停滞 ").append(devStaleDays).append(" 天");
        }
        if (openBlockers != null && openBlockers > 0) {
            text.append("；未处理 blocker ").append(openBlockers).append(" 个");
        }
        return text.toString();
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

    private static String riskReason(int staleDays, BigDecimal owed, BigDecimal fulfill, BigDecimal avgCut) {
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
