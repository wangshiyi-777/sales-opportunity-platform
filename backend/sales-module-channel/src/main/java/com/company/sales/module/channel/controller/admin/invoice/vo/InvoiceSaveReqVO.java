package com.company.sales.module.channel.controller.admin.invoice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;

@Schema(description = "管理后台 - 开票记录新增/修改（待开票草稿）Request VO")
@Data
public class InvoiceSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "并发版本，修改时必填")
    private Integer lockVersion;

    private Long contractId;

    /** 兼容原单期发票入口。 */
    private Long receivablePlanId;

    @Valid
    private List<Allocation> allocations;

    public record Allocation(@NotNull Long receivablePlanId, @NotNull BigDecimal amount) {}

    @Schema(description = "内部开票编号，留空自动生成")
    @Size(max = 64, message = "开票编号长度超限")
    private String code;

    @Schema(description = "录入幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "幂等键不能为空")
    @Size(max = 100, message = "幂等键长度超限")
    private String requestKey;

    @Schema(description = "发票类型：normal 普票、special 专票", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "发票类型不能为空")
    private String invoiceType;

    @Schema(description = "购方主体")
    private Long buyerPartyId;

    @Schema(description = "价税合计金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开票金额不能为空")
    private BigDecimal amount;

    @Schema(description = "税率（%）")
    @DecimalMin(value = "0", message = "税率不能为负")
    @DecimalMax(value = "100", message = "税率不能超过 100")
    private BigDecimal taxRate;

    @Schema(description = "开票负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开票负责人不能为空")
    private Long ownerUserId;

    @Schema(description = "附件编号数组 JSON")
    private String attachmentFileIds;

    @Schema(description = "备注")
    @Size(max = 1000, message = "备注长度超限")
    private String remark;
}
