package com.company.sales.module.channel.controller.admin.notificationdraft.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 待人工确认的外部消息 Response VO")
@Data
@ExcelIgnoreUnannotated
public class NotificationDraftRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;
    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "来源业务待办")
    @ExcelProperty("来源业务待办")
    private Long taskId;

    @Schema(description = "拟发送渠道", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("拟发送渠道")
    private String channel;

    @Schema(description = "拟发送联系人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("拟发送联系人")
    private Long recipientContactId;

    @Schema(description = "收件地址或账号快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("收件地址或账号快照")
    private String recipientSnapshot;

    @Schema(description = "待确认消息正文", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("待确认消息正文")
    private String content;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_notification_draft_status")
    private String status;

    @Schema(description = "授权发送用户")
    @ExcelProperty("授权发送用户")
    private Long approvedBy;

    @Schema(description = "授权时间")
    @ExcelProperty("授权时间")
    private LocalDateTime approvedTime;

    @Schema(description = "已确认正文与收件人哈希")
    @ExcelProperty("已确认正文与收件人哈希")
    private String approvedContentHash;

    @Schema(description = "实际发送时间")
    @ExcelProperty("实际发送时间")
    private LocalDateTime sentTime;

    @Schema(description = "外部消息服务回执编号")
    @ExcelProperty("外部消息服务回执编号")
    private String providerMessageId;

    @Schema(description = "外部发送幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("外部发送幂等键")
    private String requestKey;

    @Schema(description = "失败原因摘要，不含密钥")
    @ExcelProperty("失败原因摘要，不含密钥")
    private String errorSummary;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
