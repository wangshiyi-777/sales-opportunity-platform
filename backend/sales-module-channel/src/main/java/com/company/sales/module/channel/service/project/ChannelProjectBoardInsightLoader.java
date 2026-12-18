package com.company.sales.module.channel.service.project;

import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityInsightRespVO;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * R5-08：看板洞察（欠款 / 卡了几天 / 风险 / 研发停滞）的批量预取与填充。
 *
 * <p>从 {@link ChannelProjectBoardService} 抽出来，一是让整张看板只调一次
 * {@link ChannelOpportunityInsightService#insights(List)}（原来每 500 行一块就调一次，
 * 而每次内部都要重算欠款明细、卡住单、项目风险与待确认线索，翻页越深越浪费），
 * 二是避免主服务继续膨胀。
 *
 * <p>降级口径与原来逐块调用完全一致：整批抛异常时整张看板都不填洞察，不半填。
 */
@Slf4j
final class ChannelProjectBoardInsightLoader {

    private final ChannelOpportunityInsightService insightService;

    ChannelProjectBoardInsightLoader(ChannelOpportunityInsightService insightService) {
        this.insightService = insightService;
    }

    /**
     * 一次取回这批商机的洞察，按商机 id 建索引；没有权限/查询失败时返回空 Map（调用方不填任何列）。
     */
    Map<Long, OpportunityInsightRespVO> load(List<Long> ids) {
        Map<Long, OpportunityInsightRespVO> insights = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return insights;
        }
        try {
            for (OpportunityInsightRespVO item : insightService.insights(ids)) {
                insights.put(item.getOpportunityId(), item);
            }
        } catch (RuntimeException error) {
            // P2-4：降级本身是设计行为（无权限/查询失败不该让整张看板 500），但不能完全静默，
            // 否则线上只能看到「欠款列整片空白」却无处排查。只打消息，不带业务数据。
            log.warn("看板洞察加载失败，已降级: {}", error.getMessage());
            return new LinkedHashMap<>();
        }
        return insights;
    }

    /** 把洞察列填进看板行；这一行没有洞察就整组留空（与原来逐行 skip 一致）。 */
    static void applyTo(List<ChannelProjectBoardRespVO.Row> rows, Map<Long, OpportunityInsightRespVO> insights) {
        if (rows == null || rows.isEmpty() || insights == null || insights.isEmpty()) {
            return;
        }
        for (ChannelProjectBoardRespVO.Row row : rows) {
            OpportunityInsightRespVO item = insights.get(row.getOpportunityId());
            if (item == null) {
                continue;
            }
            row.setOwedAmount(item.getOwedAmount());
            row.setStuckDays(item.getStuckDays());
            row.setStuckType(item.getStuckType());
            row.setRiskLevel(item.getRiskLevel());
            row.setRiskReason(item.getRiskReason());
            row.setDevStaleDays(item.getDevStaleDays());
            row.setOpenBlockers(item.getOpenBlockers());
            row.setDevNeedRepo(item.getDevNeedRepo());
        }
    }
}
