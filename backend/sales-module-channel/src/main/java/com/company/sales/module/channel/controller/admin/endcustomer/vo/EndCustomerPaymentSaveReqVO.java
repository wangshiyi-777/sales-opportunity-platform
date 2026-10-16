package com.company.sales.module.channel.controller.admin.endcustomer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 最终客户回款 新增 Request VO")
@Data
public class EndCustomerPaymentSaveReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "最终客户付款日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "付款日期不能为空")
    private LocalDate payDate;

    @Schema(description = "金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "金额不能为空")
    private BigDecimal amount;

    @Schema(description = "来源：telecom 电信告知、public 公开信息、customer 客户告知", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "来源不能为空")
    private String source;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "凭证编号 JSON 数组")
    private String fileIds;

    @Schema(description = "幂等键")
    private String requestKey;
}
