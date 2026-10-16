package com.company.sales.module.channel.controller.admin.scenario.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 情景推演单项目结果 Response VO")
@Data
public class ScenarioProjectResultVO {

    @Schema(description = "商机编号（编辑已有项目时有值）")
    private Long opportunityId;
    @Schema(description = "渠道主体")
    private Long channelPartyId;
    @Schema(description = "渠道名称")
    private String channelName;

    @Schema(description = "开发成本差额 = 成本价 − 约定价")
    private BigDecimal costGap;
    @Schema(description = "实际收款差额 = 约定价 − 预计合同价")
    private BigDecimal collectionGap;
    @Schema(description = "本项目计入欠款的差额（正数部分之和）")
    private BigDecimal projectGap;

    @Schema(description = "该渠道推演前欠款（已扣已还）")
    private BigDecimal currentChannelDebt;
    @Schema(description = "该渠道推演后欠款")
    private BigDecimal afterChannelDebt;
}
