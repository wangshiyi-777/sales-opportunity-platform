package com.company.sales.module.channel.controller.admin.projectrisk.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目风险评分 Response VO")
@Data
public class ProjectRiskRespVO {

    private Long opportunityId;
    private String opportunityName;
    private String stage;

    /** E-84：人工登记的发生概率 / 影响（1~5），为空表示没人工打分 */
    private Integer riskProbability;
    private Integer riskImpact;

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "风险分 0-100，越高越需关注")
    private BigDecimal score;
    @Schema(description = "风险等级：high 高、medium 中、low 低")
    private String level;
    @Schema(description = "风险原因")
    private String reason;

    @Schema(description = "停留天数：距最近一次进展/赢单/创建的天数")
    private Integer staleDays;
    @Schema(description = "欠款金额（成本价差额 + 收款差额正数部分）")
    private BigDecimal owed;
    private BigDecimal promiseFulfillRate;
    private BigDecimal avgPriceCut;
    private Integer avgCollectionDays;

    @Schema(description = "开发停滞天数：交付中的定开项目距最近一次提交/合并请求更新的天数")
    private Integer devStaleDays;
    @Schema(description = "未关闭的 blocker 问题数")
    private Integer openBlockers;
    @Schema(description = "交付中的定开项目还没挂仓库")
    private Boolean devNeedRepo;
}
