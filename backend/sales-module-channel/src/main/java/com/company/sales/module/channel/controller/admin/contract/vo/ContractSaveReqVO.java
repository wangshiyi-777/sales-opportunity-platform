package com.company.sales.module.channel.controller.admin.contract.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 上游与本方合同新增/修改 Request VO")
@Data
public class ContractSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "内部合同编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "内部合同编码不能为空")
    @Size(max = 64, message = "内部合同编码长度超限")
    private String code;

    @Schema(description = "对方合同编号")
    @Size(max = 100, message = "对方合同编号长度超限")
    private String externalNo;

    @Schema(description = "合同名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "合同名称不能为空")
    @Size(max = 200, message = "合同名称长度超限")
    private String name;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类型不能为空")
    @Size(max = 16, message = "类型长度超限")
    private String kind;

    @Schema(description = "对应已确认报价版本")
    private Long quoteVersionId;

    @Schema(description = "金额汇总归属渠道，直客为空")
    private Long settlementChannelPartyId;

    @Schema(description = "合同负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "基础合同总额；本方为应收依据，上游仅为参考")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "币种不能为空")
    @Size(max = 3, message = "币种长度超限")
    private String currency;

    @Schema(description = "预期签署截止日期")
    private LocalDate signDueDate;

    @Schema(description = "实际签署日期")
    private LocalDate signedDate;

    @Schema(description = "生效日期")
    private LocalDate effectiveDate;

    @Schema(description = "约定到期日期")
    private LocalDate endDate;

    @Schema(description = "是否按年（年费/续签合同），到期前提醒续签和开票")
    private Boolean annual;

    @Schema(description = "年费金额（按年合同）")
    private java.math.BigDecimal annualAmount;

    @Schema(description = "合同及签署附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "合同备注")
    @Size(max = 65535, message = "合同备注长度超限")
    private String remark;

    private java.math.BigDecimal defaultTaxRate;
    private String defaultInvoiceType;
    private java.math.BigDecimal warrantyRatio;
    private Integer warrantyMonths;
}
