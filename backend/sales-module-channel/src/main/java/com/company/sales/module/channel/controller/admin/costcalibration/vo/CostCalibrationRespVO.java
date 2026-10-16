package com.company.sales.module.channel.controller.admin.costcalibration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 成本价校准 Response VO")
@Data
public class CostCalibrationRespVO {

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "参与统计的项目数")
    private Integer sampleCount;
    @Schema(description = "报价成本合计")
    private BigDecimal totalQuoted;
    @Schema(description = "实际成本合计")
    private BigDecimal totalActual;
    @Schema(description = "平均偏差率 = 各项偏差率均值")
    private BigDecimal avgDeviationRate;

    private List<CostCalibrationItemVO> items;
}
