package com.company.sales.module.channel.controller.admin.opportunity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 商机成本价/约定价修改 Request VO")
@Data
public class OpportunityPriceReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long id;

    @Schema(description = "并发版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "并发版本不能为空")
    private Integer lockVersion;

    @Schema(description = "成本价（我们报的开发成本），为空表示未知")
    private BigDecimal costPrice;

    @Schema(description = "约定价（电信约定给我们的价格），为空表示未知")
    private BigDecimal agreedPrice;
}
