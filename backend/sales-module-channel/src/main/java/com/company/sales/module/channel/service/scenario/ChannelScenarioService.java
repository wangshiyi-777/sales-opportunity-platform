package com.company.sales.module.channel.service.scenario;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioChannelDebtVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioProjectReqVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioProjectResultVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioSimulateReqVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioSimulateRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 情景推演：一次改动多个项目的三价，预估各渠道欠款接单前后。
 *
 * <p>口径与 {@link ChannelDebtService} 保持一致：欠款 = 各项目（开发成本差额、实际收款差额）的正数部分之和；
 * 还欠 = 欠款 − 已还。推演不落库，只返回估算。
 */
@Service
public class ChannelScenarioService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    /** 欠款明细：私密权限给全量，其他人只给可见范围内的 */
    private java.util.List<DebtProjectRespVO> debtProjectsVisibleToActor() {
        if (businessGuard.hasPermission("channel:finance:secret")) {
            return debtService.projectsAsSystem();
        }
        java.util.Set<Long> visible = new java.util.HashSet<>(jdbcTemplate.queryForList(
                "SELECT op.id FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND "
                        + businessGuard.visibility("op", false),
                Long.class, ChannelTenantContext.tenantId()));
        return debtService.projectsAsSystem().stream()
                .filter(project -> project.getOpportunityId() != null && visible.contains(project.getOpportunityId()))
                .toList();
    }

    public ScenarioSimulateRespVO simulate(ScenarioSimulateReqVO request) {
        businessGuard.requirePermission("channel:scenario:query");
        Long tenant = ChannelTenantContext.tenantId();
        Set<Long> excluded = request.getProjects().stream().map(ScenarioProjectReqVO::getOpportunityId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());

        // 现有欠款按渠道汇总（与欠款页同口径：正数差额相加），排除被推演覆盖的项目
        Map<Long, BigDecimal> owed = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        // 四期（P-3）：projectsAsSystem 跳过所有权限与可见性。
        // 有私密权限（老板 / 财务）才给全量，其他人只按自己的可见范围参与推演。
        for (DebtProjectRespVO project : debtProjectsVisibleToActor()) {
            if (excluded.contains(project.getOpportunityId())) {
                continue;
            }
            Long key = channelKey(project.getChannelPartyId());
            BigDecimal gap = BigDecimal.ZERO;
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                gap = gap.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                gap = gap.add(project.getCollectionGap());
            }
            owed.merge(key, gap, BigDecimal::add);
            names.putIfAbsent(key, project.getChannelName());
        }
        // 已还按渠道冲减（未指定的归入「未指定渠道」）
        Map<Long, BigDecimal> repaid = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT channel_party_id, COALESCE(SUM(amount),0) AS amount"
                + " FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0 GROUP BY channel_party_id", tenant)) {
            Long key = channelKey(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            repaid.put(key, decimal(row.get("amount")));
        }

        Map<Long, BigDecimal> newGapByChannel = new LinkedHashMap<>();
        List<ScenarioProjectResultVO> projects = new ArrayList<>();
        for (ScenarioProjectReqVO input : request.getProjects()) {
            Long key = channelKey(input.getChannelPartyId());
            BigDecimal costGap = subtract(input.getCostPrice(), input.getAgreedPrice());
            BigDecimal collectionGap = subtract(input.getAgreedPrice(), input.getExpectedContractAmount());
            BigDecimal projectGap = positive(costGap).add(positive(collectionGap));

            ScenarioProjectResultVO result = new ScenarioProjectResultVO();
            result.setOpportunityId(input.getOpportunityId());
            result.setChannelPartyId(input.getChannelPartyId());
            result.setChannelName(names.get(key));
            result.setCostGap(costGap);
            result.setCollectionGap(collectionGap);
            result.setProjectGap(projectGap);
            result.setCurrentChannelDebt(currentDebt(owed, repaid, key));

            newGapByChannel.merge(key, projectGap, BigDecimal::add);
            result.setAfterChannelDebt(currentDebt(owed, repaid, key).add(newGapByChannel.get(key)));
            projects.add(result);
        }

        ScenarioSimulateRespVO vo = new ScenarioSimulateRespVO();
        vo.setProjects(projects);
        BigDecimal totalCurrent = BigDecimal.ZERO;
        BigDecimal totalNew = BigDecimal.ZERO;
        List<ScenarioChannelDebtVO> channels = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : newGapByChannel.entrySet()) {
            Long key = entry.getKey();
            BigDecimal current = currentDebt(owed, repaid, key);
            ScenarioChannelDebtVO channel = new ScenarioChannelDebtVO();
            channel.setChannelPartyId(key);
            channel.setChannelName(key == 0L ? "未指定渠道" : names.get(key));
            channel.setCurrentDebt(current);
            channel.setNewGap(entry.getValue());
            channel.setAfterDebt(current.add(entry.getValue()));
            channels.add(channel);
            totalCurrent = totalCurrent.add(current);
            totalNew = totalNew.add(entry.getValue());
        }
        vo.setChannels(channels);
        vo.setTotalCurrentDebt(totalCurrent);
        vo.setTotalNewGap(totalNew);
        vo.setTotalAfterDebt(totalCurrent.add(totalNew));
        return vo;
    }

    private static BigDecimal currentDebt(Map<Long, BigDecimal> owed, Map<Long, BigDecimal> repaid, Long key) {
        return owed.getOrDefault(key, BigDecimal.ZERO).subtract(repaid.getOrDefault(key, BigDecimal.ZERO));
    }

    private static Long channelKey(Long channelPartyId) {
        return channelPartyId == null ? 0L : channelPartyId;
    }

    private static BigDecimal subtract(BigDecimal left, BigDecimal right) {
        return left == null || right == null ? null : left.subtract(right);
    }

    private static BigDecimal positive(BigDecimal value) {
        return value != null && value.signum() > 0 ? value : BigDecimal.ZERO;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
