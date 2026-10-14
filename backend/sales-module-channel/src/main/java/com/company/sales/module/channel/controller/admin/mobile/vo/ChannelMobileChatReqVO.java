package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "移动端 - AI 对话请求")
@Data
public class ChannelMobileChatReqVO {

    @Schema(description = "用户消息", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "消息不能为空")
    @Size(max = 2000, message = "消息不能超过 2000 字")
    private String message;

    @Schema(description = "当前锁定的商机编号（可选，作为对话上下文）")
    private Long opportunityId;

}
