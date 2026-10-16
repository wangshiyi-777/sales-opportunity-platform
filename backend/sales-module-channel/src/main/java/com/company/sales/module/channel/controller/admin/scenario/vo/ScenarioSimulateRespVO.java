package com.company.sales.module.channel.controller.admin.scenario.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 情景推演 Response VO")
@Data
public class ScenarioSimulateRespVO {

    @Schema(description = "各项目差额明细")
    private List<ScenarioProjectResultVO> projects;

    @Schema(description = "涉及的渠道：推演前后欠款")
    private List<ScenarioChannelDebtVO> channels;

    @Schema(description = "涉及渠道推演前欠款合计")
    private BigDecimal totalCurrentDebt;
    @Schema(description = "本次新增差额合计")
    private BigDecimal totalNewGap;
    @Schema(description = "涉及渠道推演后欠款合计")
    private BigDecimal totalAfterDebt;
}
