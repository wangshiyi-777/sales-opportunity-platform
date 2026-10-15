package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 回款通道费")
@Data
public class CollectionFeeRespVO {
    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private Long collectionPartyId;
    private String collectionPartyName;
    @Schema(description = "扣法：contract 签约时扣、receipt 回款时扣")
    private String deductMode;
    private BigDecimal rate;
    private BigDecimal baseAmount;
    private BigDecimal amount;
    private LocalDate occurredDate;
    private String source;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
}
