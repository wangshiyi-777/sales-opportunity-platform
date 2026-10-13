package com.company.sales.module.channel.controller.admin.quoteitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 分层报价明细快照新增/修改 Request VO")
@Data
public class QuoteItemSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "报价版本编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "报价版本编号不能为空")
    private Long quoteVersionId;

    @Schema(description = "对应功能明细，费用项可为空")
    private Long solutionItemId;

    @Schema(description = "报价内明细序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "报价内明细序号不能为空")
    private Integer itemNo;

    @Schema(description = "功能或费用名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "功能或费用名称快照不能为空")
    @Size(max = 200, message = "功能或费用名称快照长度超限")
    private String name;

    @Schema(description = "报价范围快照")
    @Size(max = 65535, message = "报价范围快照长度超限")
    private String description;

    @Schema(description = "本项我方成本估算")
    private BigDecimal ourCostAmount;

    @Schema(description = "本项给渠道结算报价")
    private BigDecimal channelSettlementAmount;

    @Schema(description = "本项渠道对外报价，未知为空")
    private BigDecimal channelExternalAmount;

}
