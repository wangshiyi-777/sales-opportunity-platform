package com.company.sales.module.channel.controller.admin.solutionitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 版本化功能清单明细新增/修改 Request VO")
@Data
public class SolutionItemSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "方案版本编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案版本编号不能为空")
    private Long solutionVersionId;

    @Schema(description = "来源需求编号")
    private Long requirementId;

    @Schema(description = "版本内明细序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "版本内明细序号不能为空")
    private Integer itemNo;

    @Schema(description = "功能模块名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "功能模块名称不能为空")
    @Size(max = 100, message = "功能模块名称长度超限")
    private String moduleName;

    @Schema(description = "功能名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "功能名称不能为空")
    @Size(max = 200, message = "功能名称长度超限")
    private String name;

    @Schema(description = "范围描述快照")
    @Size(max = 65535, message = "范围描述快照长度超限")
    private String description;

    @Schema(description = "验收标准快照")
    @Size(max = 65535, message = "验收标准快照长度超限")
    private String acceptanceCriteria;

    @Schema(description = "预估人天，未知为空")
    private BigDecimal estimatedDays;

    @Schema(description = "备注")
    @Size(max = 65535, message = "备注长度超限")
    private String remark;

}
