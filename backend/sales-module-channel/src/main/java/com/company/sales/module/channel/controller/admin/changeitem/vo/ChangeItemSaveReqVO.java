package com.company.sales.module.channel.controller.admin.changeitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目变更明细新增/修改 Request VO")
@Data
public class ChangeItemSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "变更单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long changeId;

    @Schema(description = "单内序号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer itemNo;

    @Schema(description = "动作", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "动作不能为空")
    @Size(max = 16, message = "动作长度超限")
    private String action;

    @Schema(description = "修改或移除的原交付范围编号")
    private Long originalScopeId;

    @Schema(description = "变更后功能名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "变更后功能名称快照不能为空")
    @Size(max = 200, message = "变更后功能名称快照长度超限")
    private String name;

    @Schema(description = "变更范围描述")
    @Size(max = 65535, message = "变更范围描述长度超限")
    private String description;

    @Schema(description = "变更验收标准")
    @Size(max = 65535, message = "变更验收标准长度超限")
    private String acceptanceCriteria;

    @Schema(description = "人天增减评估")
    private BigDecimal estimatedDaysDelta;

}
