package com.company.sales.module.channel.controller.admin.party.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 渠道与客户一行")
@Data
public class PartyOverviewRespVO {

    private Long partyId;
    private String name;
    private String form;
    @Schema(description = "Excel 别名个数")
    private Integer aliasCount;

    @Schema(description = "在谈项目数")
    private Integer projectCount;
    private Integer wonCount;
    private Integer lostCount;

    @Schema(description = "本方合同额（有效金额）")
    private BigDecimal contractAmount;
    @Schema(description = "已收")
    private BigDecimal received;
    @Schema(description = "还欠（与电信欠款页 byChannel 一致）")
    private BigDecimal owed;
    @Schema(description = "承诺兑现率")
    private BigDecimal promiseFulfillRate;

    @Schema(description = "兑现率的样本量（已到期或已结案的承诺笔数）；太少时别把比率当结论")
    private Integer promiseSampleCount;

    @Schema(description = "最近联系（跟进或催款）")
    private LocalDate lastContactDate;
    /** E-54：最近一次已签本方合同的签署日（名录「最近一次成交」） */
    private LocalDate lastWonDate;
    private String mainContactName;
    private String mainContactPhone;

}
