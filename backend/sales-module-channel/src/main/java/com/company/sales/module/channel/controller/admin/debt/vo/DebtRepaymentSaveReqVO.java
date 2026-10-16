package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 登记电信还款")
@Data
public class DebtRepaymentSaveReqVO {

    @Schema(description = "还款金额（元）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "还款金额不能为空")
    private BigDecimal amount;

    @Schema(description = "还款日期，默认今天")
    private LocalDate repaidDate;

    @Schema(description = "还款方式：cash 现金、offset 项目抵债，默认 cash")
    private String repayKind;

    @Schema(description = "抵债的补偿项目商机编号，还款方式为 offset 时必填")
    private Long offsetOpportunityId;

    @Schema(description = "还款渠道主体，可空")
    private Long channelPartyId;

    @Schema(description = "计入哪条还款承诺，可空")
    private Long promiseId;

    @Schema(description = "说明")
    @Size(max = 500, message = "说明不能超过 500 字")
    private String remark;

    @Schema(description = "幂等键，可空（为空时自动生成）")
    @Size(max = 100)
    private String requestKey;
}
