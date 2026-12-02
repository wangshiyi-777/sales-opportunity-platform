package com.company.sales.module.channel.controller.admin.receivableplan.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 本方合同应收计划新增/修改 Request VO")
@Data
public class ReceivablePlanSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "本方合同编号，上游合同不得生成本方应收", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "本方合同编号，上游合同不得生成本方应收不能为空")
    private Long contractId;

    @Schema(description = "合同内期次编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同内期次编号不能为空")
    private Integer installmentNo;

    @Schema(description = "应收款项名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "应收款项名称不能为空")
    @Size(max = 200, message = "应收款项名称长度超限")
    private String name;

    @Schema(description = "预计付款主体")
    private Long payerPartyId;

    @Schema(description = "本期应收金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "本期应收金额不能为空")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "币种不能为空")
    @Size(max = 3, message = "币种长度超限")
    private String currency;

    @Schema(description = "触发依据", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "触发依据不能为空")
    @Size(max = 16, message = "触发依据长度超限")
    private String triggerType;

    @Schema(description = "关联验收记录，非验收条件可为空")
    private Long acceptanceId;

    @Schema(description = "付款触发条件描述")
    @Size(max = 1000, message = "付款触发条件描述长度超限")
    private String triggerDescription;

    @Schema(description = "到期日，条件未触发时可为空")
    private LocalDate dueDate;

    @Schema(description = "账期天数：签约/验收触发时到期日 = 触发日 + 账期天数", example = "30")
    @Min(value = 0, message = "账期天数不能为负数")
    @Max(value = 3650, message = "账期天数不能超过 3650 天")
    private Integer paymentTermDays;

    private String planKind;

    private Integer warrantyDays;

    @Schema(description = "计划状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "计划状态不能为空")
    @Size(max = 16, message = "计划状态长度超限")
    private String status;

    @Schema(description = "催收负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "催收负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "来源合同金额调整单")
    private Long adjustmentId;

    @Schema(description = "应收备注")
    @Size(max = 65535, message = "应收备注长度超限")
    private String remark;

}
