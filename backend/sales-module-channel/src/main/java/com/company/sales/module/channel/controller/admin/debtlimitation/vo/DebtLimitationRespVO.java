package com.company.sales.module.channel.controller.admin.debtlimitation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 诉讼时效参考 Response VO")
@Data
public class DebtLimitationRespVO {

    private Long channelPartyId;
    private String channelName;
    @Schema(description = "涉及欠款金额")
    private BigDecimal owedAmount;

    @Schema(description = "时效参考起点（以下日期中最近的一个）")
    private LocalDate startDate;
    @Schema(description = "到期参考日 = 起点 + 3 年")
    private LocalDate dueDate;
    @Schema(description = "剩余月数（向下取整）")
    private Integer remainingMonths;
    @Schema(description = "剩余天数；为负表示已经过了到期参考日")
    private Integer remainingDays;
    @Schema(description = "是否临近（少于 6 个月）")
    private Boolean urgent;

    @Schema(description = "欠款产生日")
    private LocalDate debtSince;
    @Schema(description = "最近对账确认日")
    private LocalDate statementConfirmed;
    @Schema(description = "最近书面承诺日")
    private LocalDate writtenPromise;
    @Schema(description = "最近催款/发函日")
    private LocalDate lastClaim;
    @Schema(description = "最近还款日")
    private LocalDate lastRepayment;
}
