package com.company.sales.module.channel.controller.admin.projectscope.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 已确认交付范围快照新增/修改 Request VO")
@Data
public class ProjectScopeSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "交付项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "交付项目编号不能为空")
    private Long projectId;

    @Schema(description = "来源", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "来源不能为空")
    @Size(max = 16, message = "来源长度超限")
    private String sourceType;

    @Schema(description = "来源功能或变更明细编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "来源功能或变更明细编号不能为空")
    private Long sourceItemId;

    @Schema(description = "确认功能名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "确认功能名称快照不能为空")
    @Size(max = 200, message = "确认功能名称快照长度超限")
    private String name;

    @Schema(description = "确认范围快照")
    @Size(max = 65535, message = "确认范围快照长度超限")
    private String description;

    @Schema(description = "验收标准快照")
    @Size(max = 65535, message = "验收标准快照长度超限")
    private String acceptanceCriteria;

    @Schema(description = "状态：active有效、removed经确认移除", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态：active有效、removed经确认移除不能为空")
    @Size(max = 16, message = "状态：active有效、removed经确认移除长度超限")
    private String status;

    @Schema(description = "确认录入用户", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "确认录入用户不能为空")
    private Long confirmedBy;

    @Schema(description = "范围确认时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "范围确认时间不能为空")
    private LocalDateTime confirmedTime;

}
