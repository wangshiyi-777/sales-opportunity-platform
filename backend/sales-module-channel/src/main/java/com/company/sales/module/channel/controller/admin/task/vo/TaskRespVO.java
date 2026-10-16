package com.company.sales.module.channel.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 内部跟进与催办待办 Response VO")
@Data
@ExcelIgnoreUnannotated
public class TaskRespVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "渠道主体编号，渠道级待办（还款承诺、诉讼时效）使用")
    private Long channelPartyId;

    @Schema(description = "待办负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("待办负责人")
    private Long ownerUserId;

    @Schema(description = "来源提醒规则，人工创建可为空")
    @ExcelProperty("来源提醒规则，人工创建可为空")
    private Long ruleId;

    @Schema(description = "租户内幂等键，规则目标和风险周期组成", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("租户内幂等键，规则目标和风险周期组成")
    private String dedupKey;

    @Schema(description = "跟进或风险类型编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("跟进或风险类型编码")
    private String kind;

    @Schema(description = "关联业务资源类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("关联业务资源类型")
    private String targetType;

    @Schema(description = "关联业务资源编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("关联业务资源编号")
    private Long targetId;

    @Schema(description = "待办标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("待办标题")
    private String title;

    @Schema(description = "风险与下一步动作")
    @ExcelProperty("风险与下一步动作")
    private String content;

    @Schema(description = "待办截止时间")
    @ExcelProperty("待办截止时间")
    private LocalDateTime dueTime;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_task_status")
    private String status;

    @Schema(description = "完成人")
    @ExcelProperty("完成人")
    private Long completedBy;

    @Schema(description = "完成时间")
    @ExcelProperty("完成时间")
    private LocalDateTime completedTime;

    @Schema(description = "处理结果或催收反馈")
    @ExcelProperty("处理结果或催收反馈")
    private String result;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
