package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 回款预测 Response VO")
@Data
public class DebtForecastRespVO {

    @Schema(description = "预测月数")
    private Integer months;
    @Schema(description = "按月预测")
    private List<MonthForecast> buckets;
    @Schema(description = "计划回款合计")
    private BigDecimal planTotal;
    @Schema(description = "承诺回款合计")
    private BigDecimal promiseTotal;
    @Schema(description = "加权预计合计")
    private BigDecimal weightedTotal;
    @Schema(description = "风险最大的 5 笔")
    private List<RiskItem> topRisks;
    @Schema(description = "本月之前就已到期、仍未收清的应收笔数（已按到期月份算进最近一个月的计划回款）")
    private Integer overduePlanCount;
    @Schema(description = "承诺日已过、仍未兑现的还款承诺笔数（已算进最近一个月的承诺回款）")
    private Integer overduePromiseCount;

    @Schema(description = "按月预测")
    @Data
    public static class MonthForecast {
        @Schema(description = "月份 yyyy-MM")
        private String month;
        private BigDecimal planAmount;
        private BigDecimal promiseAmount;
        private BigDecimal totalAmount;
        @Schema(description = "加权金额 = 计划 + 承诺 × 兑现率")
        private BigDecimal weightedAmount;
    }

    @Schema(description = "风险项")
    @Data
    public static class RiskItem {
        private String source;
        private Long opportunityId;
        private String opportunityName;
        private String channelName;
        private BigDecimal amount;
        private LocalDate dueDate;
        private String reason;
    }
}
