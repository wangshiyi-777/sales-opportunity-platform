package com.company.sales.module.channel.controller.admin.similarproject.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 相似项目参考 Response VO")
@Data
public class SimilarProjectRespVO {

    private Long opportunityId;
    private String name;
    private String stage;

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "本方合同额（已签有效金额合计），未签为空")
    private BigDecimal contractAmount;
    @Schema(description = "成本价")
    private BigDecimal costPrice;
    @Schema(description = "约定价")
    private BigDecimal agreedPrice;

    private LocalDateTime closedTime;

    @Schema(description = "是否同一渠道")
    private Boolean sameChannel;
    @Schema(description = "命中的名称关键词数量")
    private Integer matchedTokens;
    @Schema(description = "相似原因")
    private String matchReason;
}
