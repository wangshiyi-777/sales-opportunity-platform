package com.company.sales.module.channel.controller.admin.notificationdraft.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 外部消息草稿修改 Request VO")
@Data
public class NotificationDraftUpdateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "并发版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "并发版本不能为空")
    private Integer lockVersion;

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

}
