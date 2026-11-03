package com.company.sales.module.channel.controller.admin.acceptance.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目验收记录新增/修改 Request VO")
@Data
public class AcceptanceSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "里程碑或验收名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "里程碑或验收名称不能为空")
    @Size(max = 200, message = "里程碑或验收名称长度超限")
    private String name;

    @Schema(description = "类型：milestone阶段、final最终", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类型：milestone阶段、final最终不能为空")
    @Size(max = 16, message = "类型：milestone阶段、final最终长度超限")
    private String kind;

    @Schema(description = "同项目内排序，越小越靠前；不传则取当前最大 +10")
    private Integer sortNo;

    @Schema(description = "状态由后端按状态机写入，无需前端传")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "计划验收日期")
    private LocalDate plannedDate;

    @Schema(description = "相对本方合同签订日的累计天数，用于按签约日排计划日期")
    private Integer offsetDays;

    @Schema(description = "实际验收时间")
    private LocalDateTime completedTime;

    @Schema(description = "录入验收用户")
    private Long confirmedBy;

    @Schema(description = "客户验收联系人")
    private Long confirmedContactId;

    @Schema(description = "验收结论或待整改项")
    @Size(max = 65535, message = "验收结论或待整改项长度超限")
    private String result;

    @Schema(description = "验收附件编号数组")
    private String attachmentFileIds;

}
