package com.company.sales.module.channel.controller.admin.pipeline.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 业务链路查询结果")
@Data
public class ChannelPipelineRespVO {

    @Schema(description = "查询类型")
    private String type;

    @Schema(description = "查询标题，如「已签合同未开票」")
    private String title;

    @Schema(description = "口径说明")
    private String definition;

    @Schema(description = "条数")
    private Integer count;

    @Schema(description = "关键金额合计（含义见 amountLabel）")
    private BigDecimal totalAmount;

    @Schema(description = "合计金额的含义，如「未开票金额」")
    private String amountLabel;

    @Schema(description = "结果行；每行含 opportunityId/opportunityName，金额字段按类型不同")
    private List<Map<String, Object>> rows;

    @Schema(description = "表头：字段 key -> 中文名，前端按顺序展示")
    private Map<String, String> columns;
}
