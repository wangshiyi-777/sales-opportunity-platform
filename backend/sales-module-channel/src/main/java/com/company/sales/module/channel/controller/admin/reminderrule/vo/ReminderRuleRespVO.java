package com.company.sales.module.channel.controller.admin.reminderrule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 租户业务提醒规则 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ReminderRuleRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "规则编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("规则编码")
    private String code;

    @Schema(description = "规则名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("规则名称")
    private String name;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "类型", converter = DictConvert.class)
    @DictFormat("channel_reminder_rule_kind")
    private String kind;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "是否启用", converter = DictConvert.class)
    @DictFormat("channel_boolean")
    private Boolean enabled;

    @Schema(description = "阈值天数，由对应规则解释", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("阈值天数，由对应规则解释")
    private Integer thresholdDays;

    @Schema(description = "持续风险再次提醒间隔天数", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("持续风险再次提醒间隔天数")
    private Integer repeatIntervalDays;

    @Schema(description = "通知渠道数组，默认仅internal_task", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("通知渠道数组，默认仅internal_task")
    private String notifyChannels;

    @Schema(description = "附加规则参数")
    @ExcelProperty("附加规则参数")
    private String parameters;

    @Schema(description = "规则说明")
    @ExcelProperty("规则说明")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
