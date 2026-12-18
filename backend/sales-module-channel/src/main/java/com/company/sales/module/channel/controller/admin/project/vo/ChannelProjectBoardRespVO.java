package com.company.sales.module.channel.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「项目」列表的一行：一个商机的全貌（谈 / 签 / 交付 / 收 + 卡在哪 + 下一步）。
 *
 * <p>阶段条四格依次是「谈 · 签 · 交付 · 收」，每格取值为 done 做完、doing 进行中、stuck 卡住、todo 还没到。
 * 具体色块由前端渲染（绿 / 蓝 / 橙 / 灰）。
 */
@Schema(description = "管理后台 - 项目列表 Response VO")
@Data
public class ChannelProjectBoardRespVO {

    @Schema(description = "各视图条数：all / talking / signed / delivering / collecting / settled / lost")
    private Map<String, Integer> counts = new LinkedHashMap<>();

    @Schema(description = "当前筛选后的总条数")
    private Long total = 0L;

    @Schema(description = "当前页")
    private List<Row> rows = new ArrayList<>();

    @Schema(description = "管理后台 - 项目列表的一行")
    @Data
    public static class Row {

        private Long opportunityId;
        @Schema(description = "商机乐观锁版本（行内推进阶段用）")
        private Integer lockVersion;
        private String code;
        private String name;

        @Schema(description = "商机阶段：new / discovery / proposal / quotation / negotiation / won / lost")
        private String stage;
        @Schema(description = "阶段中文")
        private String stageLabel;

        private Long channelPartyId;
        private String channelName;
        private String customerName;
        private String ownerName;
        @Schema(description = "商机负责人编号（前端判断「是不是我的单」用）")
        private Long ownerUserId;
        @Schema(description = "交付项目负责人编号（行内 canManageProject 按它判，与商机负责人不是一回事）")
        private Long projectOwnerUserId;

        @Schema(description = "本方合同额（已签署有效金额）")
        private BigDecimal contractAmount;
        @Schema(description = "上游（客户/渠道）合同额")
        private BigDecimal upstreamAmount;
        @Schema(description = "已开票")
        private BigDecimal invoicedAmount;
        @Schema(description = "已收（本方合同核销）")
        private BigDecimal receivedAmount;
        private BigDecimal deductedAmount;
        @Schema(description = "还欠（成本差额 + 收款差额，负数按 0）")
        private BigDecimal owedAmount;
        @Schema(description = "逾期未收")
        private BigDecimal overdueAmount;
        @Schema(description = "已签合同还没排进应收计划的金额")
        private BigDecimal unplannedAmount;

        private BigDecimal costPrice;
        private BigDecimal agreedPrice;
        private BigDecimal customerBudget;
        private BigDecimal expectedContractAmount;

        private Integer signedContractCount;
        private Integer pendingContractCount;

        @Schema(description = "交付项目状态：planned / delivering / accepting / accepted / closed / cancelled；没有交付项目为空")
        private String projectStatus;
        private String devStatusText;
        private Boolean needDev;
        private Integer projectCount;

        // ===== 四期：单行许可位（后端算好，前端据此决定按钮显隐，不再靠全局角色猜） =====
        @Schema(description = "本单有效关系：COMMERCIAL / FINANCE / DELIVERY_ONLY")
        private String relation;
        @Schema(description = "能否编辑本单商务资料（本单商务关系且具备售前能力）")
        private Boolean canWriteCommercial;
        /** P1#4：纯财务「可做财务写操作」行级许可位 */
        private Boolean canWriteFinance;
        @Schema(description = "能否管理本单交付（项目负责人或总控）")
        private Boolean canManageProject;

        @Schema(description = "当前里程碑名称：优先进行中的，没有就第一个未开始的")
        private String currentMilestone;
        @Schema(description = "当前里程碑超期天数：计划日期早于今天且未完成时 = 今天 - 计划日期，否则为空")
        private Integer milestoneOverdueDays;
        @com.fasterxml.jackson.annotation.JsonIgnore
        private Integer overdueMilestoneCount;

        @Schema(description = "缺的价格，如「成本价」「约定价」「本方合同未签」")
        private String missing;

        private String nextAction;
        private LocalDateTime nextFollowUpTime;
        private LocalDateTime lastFollowUpTime;

        @Schema(description = "卡了几天")
        private Integer stuckDays;
        @Schema(description = "unsigned_contract 赢单未签、signed_not_received 签了没收完")
        private String stuckType;
        private String riskLevel;
        private String riskReason;
        private Integer devStaleDays;
        private Integer openBlockers;
        private Boolean devNeedRepo;

        @Schema(description = "所属视图：talking / signed / delivering / collecting / settled / lost")
        private String tab;
        @Schema(description = "阶段条四格：talk / sign / deliver / collect，取值 done / doing / stuck / todo")
        private Map<String, String> segments = new LinkedHashMap<>();
    }
}
