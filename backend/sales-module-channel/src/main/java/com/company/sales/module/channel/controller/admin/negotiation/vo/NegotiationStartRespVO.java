package com.company.sales.module.channel.controller.admin.negotiation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 谈判陪练开场 Response VO")
@Data
public class NegotiationStartRespVO {

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "渠道画像角色设定（可直接作为提示词）")
    private String persona;
    @Schema(description = "对方开场白")
    private String openingLine;
    @Schema(description = "谈判建议")
    private List<String> tips;

    private BigDecimal avgPriceCut;
    private BigDecimal currentDebt;
    private BigDecimal promiseFulfillRate;
    private Integer avgCollectionDays;
}
