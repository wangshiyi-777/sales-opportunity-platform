package com.company.sales.module.channel.controller.admin.opportunity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 商机列表洞察（欠款/卡了几天/风险/线索）")
@Data
public class OpportunityInsightRespVO {

    private Long opportunityId;

    @Schema(description = "欠款（成本差额 + 收款差额，负数按 0）")
    private BigDecimal owedAmount;

    @Schema(description = "卡了几天")
    private Integer stuckDays;
    @Schema(description = "unsigned_contract 赢单未签、signed_not_received 签了没收完")
    private String stuckType;

    @Schema(description = "风险分 0-100")
    private BigDecimal riskScore;
    @Schema(description = "high / medium / low")
    private String riskLevel;
    private String riskReason;

    @Schema(description = "开发停滞天数（交付中的定开项目）")
    private Integer devStaleDays;
    @Schema(description = "未关闭的 blocker 问题数")
    private Integer openBlockers;
    @Schema(description = "交付中的定开项目还没挂仓库")
    private Boolean devNeedRepo;

    @Schema(description = "待确认线索条数")
    private Integer pendingClues;

}
