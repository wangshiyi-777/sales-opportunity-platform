package com.company.sales.module.channel.controller.admin.reminderrule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 租户业务提醒规则新增/修改 Request VO")
@Data
public class ReminderRuleSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "规则编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "规则编码不能为空")
    @Size(max = 64, message = "规则编码长度超限")
    private String code;

    @Schema(description = "规则名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "规则名称不能为空")
    @Size(max = 200, message = "规则名称长度超限")
    private String name;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类型不能为空")
    @Size(max = 32, message = "类型长度超限")
    private String kind;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "是否启用不能为空")
    private Boolean enabled;

    @Schema(description = "阈值天数，由对应规则解释", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "阈值天数，由对应规则解释不能为空")
    @Min(value = 0, message = "提醒阈值不能为负数")
    private Integer thresholdDays;

    @Schema(description = "持续风险再次提醒间隔天数", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "持续风险再次提醒间隔天数不能为空")
    @Min(value = 1, message = "重复提醒间隔至少为一天")
    private Integer repeatIntervalDays;

    @Schema(description = "通知渠道数组，默认仅internal_task", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "通知渠道数组，默认仅internal_task不能为空")
    private String notifyChannels;

    @Schema(description = "附加规则参数")
    private String parameters;

    @Schema(description = "规则说明")
    @Size(max = 65535, message = "规则说明长度超限")
    private String remark;

}
