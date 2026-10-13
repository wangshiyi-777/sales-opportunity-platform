package com.company.sales.module.channel.controller.admin.event.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 业务时间线与关键状态事件新增/修改 Request VO")
@Data
public class EventSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号，用于统一时间线", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号，用于统一时间线不能为空")
    private Long opportunityId;

    @Schema(description = "事件所属业务资源类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "事件所属业务资源类型不能为空")
    @Size(max = 32, message = "事件所属业务资源类型长度超限")
    private String targetType;

    @Schema(description = "事件所属业务资源编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "事件所属业务资源编号不能为空")
    private Long targetId;

    @Schema(description = "动作", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "动作不能为空")
    @Size(max = 64, message = "动作长度超限")
    private String action;

    @Schema(description = "操作用户，系统任务填0", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "操作用户，系统任务填0不能为空")
    private Long actorUserId;

    @Schema(description = "事件发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "事件发生时间不能为空")
    private LocalDateTime occurredTime;

    @Schema(description = "关键字段变更前快照")
    private String beforeState;

    @Schema(description = "关键字段变更后快照")
    private String afterState;

    @Schema(description = "可读事件摘要", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "可读事件摘要不能为空")
    @Size(max = 1000, message = "可读事件摘要长度超限")
    private String summary;

    @Schema(description = "事件幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "事件幂等键不能为空")
    @Size(max = 160, message = "事件幂等键长度超限")
    private String requestKey;

    @Schema(description = "关联AI调用编号")
    private Long aiRunId;

}
