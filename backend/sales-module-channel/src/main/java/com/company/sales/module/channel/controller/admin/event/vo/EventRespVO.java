package com.company.sales.module.channel.controller.admin.event.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;

@Schema(description = "管理后台 - 业务时间线与关键状态事件 Response VO")
@Data
@ExcelIgnoreUnannotated
public class EventRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号，用于统一时间线", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号，用于统一时间线")
    private Long opportunityId;

    @Schema(description = "事件所属业务资源类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("事件所属业务资源类型")
    private String targetType;

    @Schema(description = "事件所属业务资源编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("事件所属业务资源编号")
    private Long targetId;

    @Schema(description = "动作", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("动作")
    private String action;

    @Schema(description = "操作用户，系统任务填0", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("操作用户，系统任务填0")
    private Long actorUserId;

    @Schema(description = "事件发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("事件发生时间")
    private LocalDateTime occurredTime;

    @Schema(description = "关键字段变更前快照")
    @ExcelProperty("关键字段变更前快照")
    private String beforeState;

    @Schema(description = "关键字段变更后快照")
    @ExcelProperty("关键字段变更后快照")
    private String afterState;

    @Schema(description = "可读事件摘要", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("可读事件摘要")
    private String summary;

    @Schema(description = "事件幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("事件幂等键")
    private String requestKey;

    @Schema(description = "关联AI调用编号")
    @ExcelProperty("关联AI调用编号")
    private Long aiRunId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
