package com.company.sales.module.channel.controller.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 渠道经营看板汇总
 */
@Data
public class ChannelDashboardRespVO {

    /** 商机总数 */
    private Long opportunityCount;
    /** 活跃商机数（未赢单/丢单） */
    private Long activeOpportunityCount;
    /** 本方合同额合计（已签/已终止） */
    private BigDecimal ownContractAmount;
    /** 应收计划合计（有效） */
    private BigDecimal receivableAmount;
    /** 已收合计（有效核销） */
    private BigDecimal receivedAmount;
    /** 逾期未收金额 */
    private BigDecimal overdueAmount;

    /** 各类风险数量：kind -> count */
    private Map<String, Long> riskCounts;
    /** 风险明细 */
    private List<Risk> risks;
    /** 按渠道汇总 */
    private List<ChannelStat> channels;

    @Data
    public static class Risk {
        private String kind;
        private Long opportunityId;
        private String opportunityName;
        private Long ownerUserId;
        private String title;
        private LocalDateTime dueTime;
    }

    @Data
    public static class ChannelStat {
        private Long channelPartyId;
        private String channelName;
        private BigDecimal ownContractAmount;
        private BigDecimal receivableAmount;
        private BigDecimal receivedAmount;
    }
}
