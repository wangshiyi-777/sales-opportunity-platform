package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 登记回款通道费（季总扣费）")
@Data
public class CollectionFeeSaveReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机不能为空")
    private Long opportunityId;

    @Schema(description = "回款通道主体，为空时取商机上的回款通道")
    private Long collectionPartyId;

    @Schema(description = "扣法：contract 签约时扣、receipt 回款时扣", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "扣法不能为空")
    private String deductMode;

    @Schema(description = "费率，例如 0.06；按金额扣时为空")
    private BigDecimal rate;

    @Schema(description = "计费基数，按费率扣时为空则取约定价")
    private BigDecimal baseAmount;

    @Schema(description = "通道费金额（元）；按费率扣时为空则自动算")
    private BigDecimal amount;

    @Schema(description = "发生日期，默认今天")
    private LocalDate occurredDate;

    @Schema(description = "原话或备注原文")
    @Size(max = 1000)
    private String source;

    @Schema(description = "说明")
    @Size(max = 500)
    private String remark;

    @Schema(description = "幂等键，可空")
    @Size(max = 100)
    private String requestKey;
}
