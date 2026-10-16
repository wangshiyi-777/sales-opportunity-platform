package com.company.sales.module.channel.controller.admin.scenario.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 情景推演分渠道欠款 Response VO")
@Data
public class ScenarioChannelDebtVO {

    @Schema(description = "渠道主体，0 表示未指定渠道")
    private Long channelPartyId;
    @Schema(description = "渠道名称")
    private String channelName;

    @Schema(description = "推演前欠款")
    private BigDecimal currentDebt;
    @Schema(description = "本次新增差额")
    private BigDecimal newGap;
    @Schema(description = "推演后欠款")
    private BigDecimal afterDebt;
}
