package com.company.sales.module.channel.service.opportunity;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.StuckDealRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityInsightRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPageReqVO;
import com.company.sales.module.channel.controller.admin.projectrisk.vo.ProjectRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtCollectionService;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import com.company.sales.module.channel.service.importexcel.ChannelImportClueService;
import com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 商机列表洞察：欠款、卡了几天、风险、待确认线索。
 *
 * <p>整段计算放在一次 {@link ChannelDebtService#withProjectCache} 里，共用同一份欠款明细。
 * 没有 {@code channel:debt:query} 权限时，欠款/卡住/风险三项返回空，只算待确认线索。
 */
@Service
public class ChannelOpportunityInsightService {

    private static final int BATCH = 1000;
    private static final int STUCK_FOCUS_DAYS = 30;

    @Resource private OpportunityMapper opportunityMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource @org.springframework.context.annotation.Lazy private ChannelDebtService debtService;
    @Resource private ChannelDebtCollectionService collectionService;
    @Resource private ChannelProjectRiskService riskService;
    @Resource private ChannelImportClueService clueService;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 给指定商机补齐洞察列 */
    public List<OpportunityInsightRespVO> insights(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return debtService.withProjectCache(() -> {
            boolean debt = businessGuard.hasPermission("channel:debt:query") && businessGuard.hasPermission("channel:finance:secret");
            Map<Long, BigDecimal> owed = new HashMap<>();
            Map<Long, StuckDealRespVO> stuck = new HashMap<>();
            Map<Long, ProjectRiskRespVO> risk = new HashMap<>();
            if (debt) {
                for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
                    owed.put(project.getOpportunityId(), owed(project));
                }
                for (StuckDealRespVO deal : collectionService.stuckDeals(null)) {
                    StuckDealRespVO old = stuck.get(deal.getOpportunityId());
                    if (old == null || (deal.getStuckDays() != null
                            && (old.getStuckDays() == null || deal.getStuckDays() > old.getStuckDays()))) {
                        stuck.put(deal.getOpportunityId(), deal);
                    }
                }
                for (ProjectRiskRespVO item : riskService.listAll()) {
                    risk.put(item.getOpportunityId(), item);
                }
            }
            Map<Long, Integer> clues = clueService.pendingCount(ids);
            List<OpportunityInsightRespVO> result = new ArrayList<>();
            for (Long id : ids) {
                OpportunityInsightRespVO vo = new OpportunityInsightRespVO();
                vo.setOpportunityId(id);
                if (debt) {
                    vo.setOwedAmount(owed.getOrDefault(id, BigDecimal.ZERO));
                    StuckDealRespVO deal = stuck.get(id);
                    if (deal != null) {
                        vo.setStuckDays(deal.getStuckDays());
                        vo.setStuckType(deal.getType());
                    }
                    ProjectRiskRespVO item = risk.get(id);
                    if (item != null) {
                        vo.setRiskScore(item.getScore());
                        vo.setRiskLevel(item.getLevel());
                        vo.setRiskReason(item.getReason());
                        vo.setDevStaleDays(item.getDevStaleDays());
                        vo.setOpenBlockers(item.getOpenBlockers());
                        vo.setDevNeedRepo(item.getDevNeedRepo());
                    }
                }
                vo.setPendingClues(clues.getOrDefault(id, 0));
                result.add(vo);
            }
            return result;
        });
    }

    /** 「关注」分页：先算符合条件的商机编号（按数值从大到小），再按原搜索条件取可见商机、排序、分页 */
    public PageResult<OpportunityDO> pageByFocus(OpportunityPageReqVO request) {
        List<Long> focusIds = focus(request.getFocus());
        if (focusIds.isEmpty()) {
            return PageResult.empty();
        }
        List<OpportunityDO> rows = new ArrayList<>();
        for (int from = 0; from < focusIds.size(); from += BATCH) {
            rows.addAll(opportunityMapper.selectListByIds(request, focusIds.subList(from, Math.min(focusIds.size(), from + BATCH))));
        }
        Map<Long, Integer> order = new HashMap<>();
        for (int index = 0; index < focusIds.size(); index++) {
            order.put(focusIds.get(index), index);
        }
        rows.sort(Comparator.comparingInt(row -> order.getOrDefault(row.getId(), Integer.MAX_VALUE)));
        // 导出（PAGE_SIZE_NONE）要返回全部，不能只给一页
        if (request.getPageSize() != null && request.getPageSize() == PageParam.PAGE_SIZE_NONE) {
            return new PageResult<>(rows, (long) rows.size());
        }
        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 10 : request.getPageSize();
        int from = (pageNo - 1) * pageSize;
        List<OpportunityDO> page = from >= rows.size() ? List.of() : new ArrayList<>(rows.subList(from, Math.min(rows.size(), from + pageSize)));
        return new PageResult<>(page, (long) rows.size());
    }

    /** 符合条件的商机编号（按对应数值从大到小）；欠款类 focus 没有欠款权限时返回空 */
    public List<Long> focus(String focus) {
        if (focus == null || focus.isBlank()) {
            return List.of();
        }
        // 待确认线索不涉及欠款数据，不需要欠款权限
        if ("clue".equals(focus)) {
            return pendingClueFocus();
        }
        if (!businessGuard.hasPermission("channel:debt:query") || !businessGuard.hasPermission("channel:finance:secret")) {
            return List.of();
        }
        return debtService.withProjectCache(() -> switch (focus) {
            case "owed" -> {
                List<Map.Entry<Long, BigDecimal>> items = new ArrayList<>();
                for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
                    BigDecimal amount = owed(project);
                    if (amount.signum() > 0) {
                        items.add(Map.entry(project.getOpportunityId(), amount));
                    }
                }
                items.sort(Map.Entry.<Long, BigDecimal>comparingByValue().reversed());
                yield items.stream().map(Map.Entry::getKey).toList();
            }
            case "stuck" -> {
                Map<Long, Integer> days = new HashMap<>();
                for (StuckDealRespVO deal : collectionService.stuckDeals(null)) {
                    if (deal.getStuckDays() != null && deal.getStuckDays() >= STUCK_FOCUS_DAYS) {
                        days.merge(deal.getOpportunityId(), deal.getStuckDays(), Math::max);
                    }
                }
                yield days.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                        .map(Map.Entry::getKey).toList();
            }
            case "risk" -> {
                List<Map.Entry<Long, BigDecimal>> items = new ArrayList<>();
                for (ProjectRiskRespVO item : riskService.listAll()) {
                    if ("high".equals(item.getLevel())) {
                        items.add(Map.entry(item.getOpportunityId(), item.getScore() == null ? BigDecimal.ZERO : item.getScore()));
                    }
                }
                items.sort(Map.Entry.<Long, BigDecimal>comparingByValue().reversed());
                yield items.stream().map(Map.Entry::getKey).toList();
            }
            default -> List.<Long>of();
        });
    }

    private List<Long> pendingClueFocus() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT opportunity_id, COUNT(*) c FROM channel_import_clue"
                + " WHERE tenant_id=? AND deleted=0 AND status='pending' GROUP BY opportunity_id ORDER BY c DESC, opportunity_id DESC",
                ChannelTenantContext.tenantId());
        List<Long> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            result.add(((Number) row.get("opportunity_id")).longValue());
        }
        return result;
    }

    private static BigDecimal owed(DebtProjectRespVO project) {
        BigDecimal cost = project.getCostGap() == null ? BigDecimal.ZERO : project.getCostGap().max(BigDecimal.ZERO);
        BigDecimal collection = project.getCollectionGap() == null ? BigDecimal.ZERO : project.getCollectionGap().max(BigDecimal.ZERO);
        return cost.add(collection);
    }

}
