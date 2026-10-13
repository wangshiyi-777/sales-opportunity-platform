package com.company.sales.module.channel.controller.admin.notificationdraft.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 待人工确认的外部消息新增/修改 Request VO")
@Data
public class NotificationDraftSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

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

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "授权发送用户")
    private Long approvedBy;

    @Schema(description = "授权时间")
    private LocalDateTime approvedTime;

    @Schema(description = "已确认正文与收件人哈希")
    @Size(max = 64, message = "已确认正文与收件人哈希长度超限")
    private String approvedContentHash;

    @Schema(description = "实际发送时间")
    private LocalDateTime sentTime;

    @Schema(description = "外部消息服务回执编号")
    @Size(max = 200, message = "外部消息服务回执编号长度超限")
    private String providerMessageId;

    @Schema(description = "外部发送幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "外部发送幂等键不能为空")
    @Size(max = 100, message = "外部发送幂等键长度超限")
    private String requestKey;

    @Schema(description = "失败原因摘要，不含密钥")
    @Size(max = 65535, message = "失败原因摘要，不含密钥长度超限")
    private String errorSummary;

}
