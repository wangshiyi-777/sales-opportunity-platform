package com.company.sales.module.channel.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 内部跟进与催办待办新增/修改 Request VO")
@Data
public class TaskSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "待办负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "待办负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "来源提醒规则，人工创建可为空")
    private Long ruleId;

    @Schema(description = "租户内幂等键，规则目标和风险周期组成", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "租户内幂等键，规则目标和风险周期组成不能为空")
    @Size(max = 160, message = "租户内幂等键，规则目标和风险周期组成长度超限")
    private String dedupKey;

    @Schema(description = "跟进或风险类型编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "跟进或风险类型编码不能为空")
    @Size(max = 32, message = "跟进或风险类型编码长度超限")
    private String kind;

    @Schema(description = "关联业务资源类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "关联业务资源类型不能为空")
    @Size(max = 32, message = "关联业务资源类型长度超限")
    private String targetType;

    @Schema(description = "关联业务资源编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "关联业务资源编号不能为空")
    private Long targetId;

    @Schema(description = "待办标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "待办标题不能为空")
    @Size(max = 200, message = "待办标题长度超限")
    private String title;

    @Schema(description = "风险与下一步动作")
    @Size(max = 65535, message = "风险与下一步动作长度超限")
    private String content;

    @Schema(description = "待办截止时间")
    private LocalDateTime dueTime;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "完成人")
    private Long completedBy;

    @Schema(description = "完成时间")
    private LocalDateTime completedTime;

    @Schema(description = "处理结果或催收反馈")
    @Size(max = 65535, message = "处理结果或催收反馈长度超限")
    private String result;

}
