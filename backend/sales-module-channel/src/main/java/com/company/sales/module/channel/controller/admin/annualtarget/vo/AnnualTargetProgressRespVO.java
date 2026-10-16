package com.company.sales.module.channel.controller.admin.annualtarget.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 年度目标进度 Response VO")
@Data
public class AnnualTargetProgressRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "目标年度")
    private Integer year;
    @Schema(description = "用户编号，为空即全公司")
    private Long userId;
    @Schema(description = "用户昵称")
    private String userName;
    @Schema(description = "渠道主体，为空即不限渠道")
    private Long channelPartyId;
    @Schema(description = "渠道名称")
    private String channelName;

    @Schema(description = "签约目标")
    private BigDecimal signTarget;
    @Schema(description = "回款目标")
    private BigDecimal receiptTarget;
    @Schema(description = "追欠目标")
    private BigDecimal debtTarget;

    @Schema(description = "实际签约额（已签本方合同）")
    private BigDecimal signedAmount;
    @Schema(description = "实际回款额（已确认到账）")
    private BigDecimal receivedAmount;
    @Schema(description = "实际追欠额（电信还款）")
    private BigDecimal debtRecoveredAmount;

    @Schema(description = "签约完成率（0-100，目标为空时为 null）")
    private BigDecimal signRate;
    @Schema(description = "回款完成率（0-100）")
    private BigDecimal receiptRate;
    @Schema(description = "追欠完成率（0-100）")
    private BigDecimal debtRate;
}
