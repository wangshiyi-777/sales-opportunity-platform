package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "移动端 - 确认或取消 AI 预览的写操作")
@Data
public class ChannelMobileConfirmReqVO {

    @Schema(description = "待确认操作编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "操作编号不能为空")
    private Long actionId;

    @Schema(description = "true 确认执行，false 取消", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择确认或取消")
    private Boolean accept;

}
