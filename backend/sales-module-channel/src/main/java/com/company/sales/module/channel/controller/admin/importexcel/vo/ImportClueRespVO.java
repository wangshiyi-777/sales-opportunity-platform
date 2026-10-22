package com.company.sales.module.channel.controller.admin.importexcel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 备注待确认线索")
@Data
public class ImportClueRespVO {

    private Long id;
    private Long opportunityId;
    private String opportunityName;

    @Schema(description = "fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法、debt_promise 还款说法")
    private String type;
    @Schema(description = "备注原文")
    private String text;
    @Schema(description = "这句话所在的备注日期")
    private LocalDate date;

    @Schema(description = "pending 待确认、adopted 已采纳、ignored 已忽略")
    private String status;
    @Schema(description = "采纳结果说明")
    private String result;

    @Schema(description = "采纳后会做什么")
    private String suggestion;
    @Schema(description = "能否采纳")
    private Boolean adoptable;
    @Schema(description = "不能采纳的原因")
    private String blocker;

    @Schema(description = "预填金额")
    private BigDecimal amount;
    @Schema(description = "预填日期（年费到期日、还款到期日）")
    private LocalDate targetDate;
    @Schema(description = "预填费率（扣点为点数，如 6）")
    private BigDecimal rate;

}
