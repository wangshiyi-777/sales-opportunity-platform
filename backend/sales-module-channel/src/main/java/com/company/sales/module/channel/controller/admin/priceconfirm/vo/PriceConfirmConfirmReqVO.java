package com.company.sales.module.channel.controller.admin.priceconfirm.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 约定价确认函确认")
@Data
public class PriceConfirmConfirmReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机不能为空")
    private Long opportunityId;

    @Schema(description = "确认人（对方）", requiredMode = Schema.RequiredMode.REQUIRED)
    @Size(max = 100)
    private String confirmer;

    @Schema(description = "凭证类型：document 文件、chat 聊天，默认 document")
    private String evidenceType;

    @Schema(description = "确认函正文，为空时按商机约定价生成")
    @Size(max = 20000)
    private String letter;

    @Schema(description = "确认的约定价（元），为空时取商机约定价")
    private BigDecimal amount;

    @Schema(description = "幂等键，可空（为空时自动生成）")
    @Size(max = 100)
    private String requestKey;
}
