package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 催款材料包 Response VO（聚合，不落库）")
@Data
public class CollectionPackRespVO {

    private Long channelPartyId;
    private String channelName;
    private LocalDate asOfDate;

    @Schema(description = "欠款合计")
    private BigDecimal owedAmount;
    private BigDecimal repaidAmount;
    private BigDecimal outstandingAmount;
    private BigDecimal costGapAmount;
    private BigDecimal collectionGapAmount;

    @Schema(description = "项目明细（含账龄、凭证）")
    private List<DebtProjectRespVO> projects;

    @Schema(description = "按账龄分组")
    private List<DebtAgingRespVO> aging;

    @Schema(description = "近期催款日志")
    private List<CollectionLogRespVO> logs;

    @Schema(description = "还款记录")
    private List<DebtRepaymentRespVO> repayments;

    @Schema(description = "谈话要点（按项目生成）")
    private List<String> talkingPoints;

    @Schema(description = "文字版（可直接复制发微信）")
    private String textVersion;
}
