package com.company.sales.module.channel.controller.admin.annualreview.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 年度合作复盘报告 Response VO")
@Data
public class AnnualReviewRespVO {

    @Schema(description = "年度")
    private Integer year;
    @Schema(description = "渠道主体编号")
    private Long channelPartyId;
    @Schema(description = "渠道主体名称")
    private String channelName;

    @Schema(description = "项目数（当年赢单）")
    private Integer projectCount;
    @Schema(description = "合同额（当年本方合同有效金额）")
    private BigDecimal contractAmount;
    @Schema(description = "回款额（当年已确认到账）")
    private BigDecimal receivedAmount;
    @Schema(description = "电信欠款（累计欠款−已还款）")
    private BigDecimal outstandingAmount;

    @Schema(description = "平均压价幅度 =（成本价−合同价）÷成本价")
    private BigDecimal avgPriceCut;
    @Schema(description = "承诺兑现率")
    private BigDecimal promiseFulfillRate;
    @Schema(description = "已兑现承诺数")
    private Integer promiseFulfilled;
    @Schema(description = "承诺总数（不含取消）")
    private Integer promiseTotal;

    @Schema(description = "触线次数（合作底线规则命中）")
    private Integer ruleBreachCount;

    @Schema(description = "报告正文")
    private String reportText;
}
