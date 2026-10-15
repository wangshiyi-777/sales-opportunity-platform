package com.company.sales.module.channel.controller.admin.opportunity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 商机结算方式/回款通道修改 Request VO")
@Data
public class OpportunitySettlementReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long id;

    @Schema(description = "并发版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "并发版本不能为空")
    private Integer lockVersion;

    @Schema(description = "结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总），为空表示未知")
    private String settlementMethod;

    @Schema(description = "回款通道主体编号（如季总），为空表示直接回款")
    private Long collectionPartyId;
}
