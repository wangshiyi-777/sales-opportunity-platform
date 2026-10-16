package com.company.sales.module.channel.controller.admin.monthlyreview.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 月度复盘 Response VO")
@Data
public class MonthlyReviewRespVO {

    @Schema(description = "月份 YYYY-MM")
    private String month;

    @Schema(description = "本月签约数（本方合同）")
    private Integer signedCount = 0;

    @Schema(description = "本月签约额")
    private BigDecimal signedAmount = BigDecimal.ZERO;

    @Schema(description = "本月回款额")
    private BigDecimal receivedAmount = BigDecimal.ZERO;

    @Schema(description = "本月电信还款额")
    private BigDecimal repaymentAmount = BigDecimal.ZERO;

    @Schema(description = "当前欠款（生成时点）")
    private BigDecimal debtCurrent = BigDecimal.ZERO;

    @Schema(description = "欠款变化（相对上一次已保存的复盘，首次为空）")
    private BigDecimal debtChange;

    @Schema(description = "风险要点")
    private List<String> risks = new ArrayList<>();

    @Schema(description = "复盘正文")
    private String content;

    @Schema(description = "是否已保存")
    private Boolean saved = false;

    private LocalDateTime createTime;
}
