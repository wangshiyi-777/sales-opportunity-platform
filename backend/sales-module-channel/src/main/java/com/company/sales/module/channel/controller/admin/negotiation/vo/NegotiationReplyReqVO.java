package com.company.sales.module.channel.controller.admin.negotiation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "管理后台 - 谈判陪练对练 Request VO")
@Data
public class NegotiationReplyReqVO {

    @Schema(description = "渠道主体编号")
    private Long channelPartyId;

    @Schema(description = "我方说的话", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请先输入你的话")
    private String message;
}
