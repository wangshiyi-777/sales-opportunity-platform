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
    /** 渠道/客户合同额合计（上游合同已签/已终止，含已确认调整） */
    private BigDecimal upstreamContractAmount;
    /** 本方合同额合计（已签/已终止，含已确认调整） */
    private BigDecimal ownContractAmount;
    /** 待签本方合同数 */
    private Long pendingOwnContractCount;
    /** 待签本方合同已填金额合计 */
    private BigDecimal pendingOwnContractAmount;
    /** 老板问题 1：电信签了（赢单）还没跟我们签的商机数；按负责人筛选时为空 */
    private Integer wonNotSignedCount;
    /** 上述商机的约定价合计 */
    private BigDecimal wonNotSignedAmount;
    /** 老板问题 2：签了还没收完款的商机数；按负责人筛选时为空 */
    private Integer signedNotReceivedCount;
    /** 未收 = 本方合同额 - 已收（含未排计划部分） */
    private BigDecimal unpaidAmount;
    /** 本方合同额中尚未排入应收计划的部分 */
    private BigDecimal unplannedAmount;
    /** 已开票金额 */
    private BigDecimal invoicedAmount;
    /** 已签未开票金额 */
    private BigDecimal uninvoicedAmount;
    /** 开票未收金额 */
    private BigDecimal invoicedUnreceivedAmount;
    /** 按阶段统计的商机漏斗 */
    private List<StageStat> stages;
    /** 应收计划合计（有效） */
    private BigDecimal receivableAmount;
    /** 已收合计（有效核销） */
    private BigDecimal receivedAmount;
    /** 逾期未收金额 */
    private BigDecimal overdueAmount;

    /** 交付中：按验收付款、项目还没验收的应收金额 */
    private BigDecimal deliveringAmount;

    /** 研发：交付中的定开项目数 */
    private Long deliveringProjectCount;
    /** 研发：本周提交数 */
    private Long weekCommitCount;
    /** 研发：未处理的 blocker 问题数 */
    private Long openBlockerCount;

    /** 各类风险数量：kind -> count */
    private Map<String, Long> riskCounts;
    /** 风险明细 */
    private List<Risk> risks;
    /** 四期：被折叠的「超过 60 天静态缺漏」条数（0 表示没有，前端据此决定是否显示折叠条） */
    private Long staleRiskCount;
    /** 按权限被挡掉的待办：让工作台说清「不是没有了，是你没权限看」，而不是悄悄不显示 */
    private HiddenRiskCountsPermission hidden;
    /** 按渠道汇总 */
    private List<ChannelStat> channels;

    @Data
    public static class Risk {
        private String kind;
        private Long opportunityId;
        /** 渠道级待办（还款承诺、诉讼时效）的渠道，供「记催款」直接带出 */
        private Long channelPartyId;
        private String opportunityName;
        private Long ownerUserId;
        private String title;
        private LocalDateTime dueTime;
        /** 风险对象类型（如 acceptance 里程碑）与编号，供「更新进度」精确定位 */
        private String targetType;
        private Long targetId;
        /** 收款类待办（逾期回款/开票未收）对应的本方合同编号，供「一键催办」直接带出 */
        private Long contractId;
        /** 收款类待办的应收金额（元） */
        private BigDecimal amount;
        /** 这单上次有人动是几天前，一眼看出哪些催款单已经晾了很久 */
        private Integer daysSinceProgress;
        /** 最近一次跟进的方式（如「上次电话」）；没跟进过为空 */
        private String lastTouchSummary;
        /** 静默指纹：首页行尾「顺延 / 完成」原样回传给 /channel/task/snooze */
        private String fingerprint;
    }

    /** 被权限挡掉的待办数量（只给条数，不给任何客户名与金额） */
    @Data
    public static class HiddenRiskCountsPermission {
        /** 渠道级待办（欠款承诺、诉讼时效）被挡掉的渠道数；需要 channel:debt:query */
        private Long channelTaskCount;
        /** 收款类待办（逾期回款、开票未收）被挡掉的条数；需要 channel:receivable-plan:query */
        private Long receivableTaskCount;
    }

    @Data
    public static class StageStat {
        private String stage;
        private Long count;
        /** 该阶段商机的客户预算合计（已填的部分） */
        private BigDecimal budgetAmount;
    }

    @Data
    public static class ChannelStat {
        /** 渠道主体编号；为空表示未指定渠道（直客） */
        private Long channelPartyId;
        private String channelName;
        private BigDecimal upstreamContractAmount;
        private BigDecimal ownContractAmount;
        private BigDecimal receivableAmount;
        private BigDecimal receivedAmount;
        private BigDecimal unpaidAmount;
    }
}
