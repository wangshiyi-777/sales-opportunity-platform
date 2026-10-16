package com.company.sales.module.channel.controller.admin.partyhealth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 渠道健康度 Response VO")
@Data
public class PartyHealthRespVO {

    private Long channelPartyId;
    private String channelName;
    private LocalDate statDate;

    @Schema(description = "健康度综合分 0-100，越高越健康")
    private BigDecimal score;
    @Schema(description = "等级：excellent 优秀、good 良好、fair 一般、warning 预警")
    private String level;

    @Schema(description = "是否预警（较上次快照下降超过阈值）")
    private Boolean warn;
    @Schema(description = "较上次快照的变化值")
    private BigDecimal trend;
    private BigDecimal prevScore;
    private LocalDate prevStatDate;

    private BigDecimal avgPriceCut;
    private BigDecimal currentDebt;
    private BigDecimal promiseFulfillRate;
    private Integer avgCollectionDays;
    private BigDecimal contractAmount;

    @Schema(description = "各分项得分与原始指标 JSON")
    private String detail;
}
