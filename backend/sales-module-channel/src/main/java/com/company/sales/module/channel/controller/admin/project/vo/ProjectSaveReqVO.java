package com.company.sales.module.channel.controller.admin.project.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 交付项目新增/修改 Request VO")
@Data
public class ProjectSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "来源商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "来源商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "本方合同，可先交付后签署")
    private Long ownContractId;

    @Schema(description = "已确认的基线方案版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "已确认的基线方案版本不能为空")
    private Long baselineSolutionVersionId;

    @Schema(description = "项目编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "项目编码不能为空")
    @Size(max = 64, message = "项目编码长度超限")
    private String code;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "项目名称不能为空")
    @Size(max = 200, message = "项目名称长度超限")
    private String name;

    @Schema(description = "交付负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "交付负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "计划开始日期")
    private LocalDate plannedStartDate;

    @Schema(description = "计划结束日期")
    private LocalDate plannedEndDate;

    @Schema(description = "实际开始日期")
    private LocalDate actualStartDate;

    @Schema(description = "实际结束日期")
    private LocalDate actualEndDate;

    @Schema(description = "项目备注")
    @Size(max = 65535, message = "项目备注长度超限")
    private String remark;

}
