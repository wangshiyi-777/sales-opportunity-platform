package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 沟通纪要助手 Request VO")
@Data
public class ChannelMeetingMinutesReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "会议/沟通记录原文", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "沟通记录原文不能为空")
    private String text;

}
