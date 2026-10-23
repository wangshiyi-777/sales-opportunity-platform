package com.company.sales.module.channel.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 待办静默（稍后提醒 / 不再提醒）")
@Data
public class RiskSnoozeReqVO {

    @Schema(description = "提醒类型", requiredMode = Schema.RequiredMode.REQUIRED)
    private String kind;

    @Schema(description = "商机编号（渠道级为空）")
    private Long opportunityId;

    @Schema(description = "渠道主体编号")
    private Long channelPartyId;

    @Schema(description = "情况指纹 kind|targetType|targetId|dueTime", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "情况指纹不能为空")
    private String fingerprint;

    @Schema(description = "静默到哪天；为空表示不再提醒（直到情况变化）")
    private LocalDate untilDate;

}
