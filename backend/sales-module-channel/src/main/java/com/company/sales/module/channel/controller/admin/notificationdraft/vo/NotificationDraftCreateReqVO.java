package com.company.sales.module.channel.controller.admin.notificationdraft.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 外部消息草稿创建 Request VO")
@Data
public class NotificationDraftCreateReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "来源业务待办")
    private Long taskId;

    @Schema(description = "拟发送渠道", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "拟发送渠道不能为空")
    @Size(max = 32, message = "拟发送渠道长度超限")
    private String channel;

    @Schema(description = "拟发送联系人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "拟发送联系人不能为空")
    private Long recipientContactId;

    @Schema(description = "收件地址或账号快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "收件地址或账号快照不能为空")
    @Size(max = 500, message = "收件地址或账号快照长度超限")
    private String recipientSnapshot;

    @Schema(description = "待确认消息正文", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "待确认消息正文不能为空")
    private String content;

    @Schema(description = "幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "幂等键不能为空")
    @Size(max = 100, message = "幂等键长度超限")
    private String requestKey;

}
