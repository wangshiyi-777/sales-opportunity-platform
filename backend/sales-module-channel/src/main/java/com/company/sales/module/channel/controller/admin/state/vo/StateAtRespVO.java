package com.company.sales.module.channel.controller.admin.state.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "管理后台 - 按日期回看 Response VO")
@Data
public class StateAtRespVO {

    @Schema(description = "回看日期")
    private String date;

    @Schema(description = "按阶段统计的商机数量（stage -> count）")
    private Map<String, Integer> stageCounts;
    @Schema(description = "商机总数")
    private Integer totalCount;

    @Schema(description = "截至该日期的本方合同有效金额合计")
    private BigDecimal contractAmount;

    @Schema(description = "重建口径说明与限制")
    private String note;
}
