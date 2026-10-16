package com.company.sales.module.channel.controller.admin.bidcalendar.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 招投标日历 事件 Response VO")
@Data
public class BidCalendarEventRespVO {

    @Schema(description = "日期")
    private LocalDate date;

    @Schema(description = "类型：opportunity_sign 预计签约、receivable_due 应收到期、promise_due 承诺到期、contract_signed 合同签署")
    private String type;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "关联记录编号")
    private Long refId;
}
