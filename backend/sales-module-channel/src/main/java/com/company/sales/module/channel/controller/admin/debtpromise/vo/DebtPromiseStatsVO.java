package com.company.sales.module.channel.controller.admin.debtpromise.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 渠道的承诺兑现情况")
@Data
public class DebtPromiseStatsVO {

    private Long channelPartyId;

    private String channelName;

    @Schema(description = "已到期的承诺数")
    private Integer dueCount = 0;

    @Schema(description = "按时足额兑现")
    private Integer onTimeCount = 0;

    @Schema(description = "晚了但兑现了")
    private Integer lateCount = 0;

    @Schema(description = "未兑现（含过期仍未足额的）")
    private Integer brokenCount = 0;

    @Schema(description = "按时兑现率（0～1），没有到期承诺时为空")
    private BigDecimal onTimeRate;

    @Schema(description = "晚兑现的平均延迟天数")
    private BigDecimal averageDelayDays;

    @Schema(description = "待兑现的承诺数与金额")
    private Integer openCount = 0;

    private BigDecimal openAmount = BigDecimal.ZERO;
}
