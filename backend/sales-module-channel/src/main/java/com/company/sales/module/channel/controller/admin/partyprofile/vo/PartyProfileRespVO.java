package com.company.sales.module.channel.controller.admin.partyprofile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 渠道画像 Response VO")
@Data
public class PartyProfileRespVO {

    private Long channelPartyId;
    private String channelName;
    private LocalDate statDate;
    @Schema(description = "统计窗口月数，0 表示全部")
    private Integer months;

    private Integer projectCount;
    private BigDecimal contractAmount;
    @Schema(description = "平均压价幅度 =（成本价−合同价）÷成本价")
    private BigDecimal avgPriceCut;
    @Schema(description = "平均回款周期（天），暂无数据时为空")
    private Integer avgCollectionDays;
    @Schema(description = "当前欠款")
    private BigDecimal currentDebt;
    @Schema(description = "承诺兑现率")
    private BigDecimal promiseFulfillRate;

    @Schema(description = "兑现率的样本量：已到期或已结案的承诺笔数；太少时别把比率当结论")
    private Integer promiseSampleCount;
    private LocalDate lastRepaymentDate;
}
