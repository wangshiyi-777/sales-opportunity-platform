package com.company.sales.module.channel.controller.admin.receivableplan.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 本方合同应收计划 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ReceivablePlanRespVO {

    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "本方合同编号，上游合同不得生成本方应收", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("本方合同编号，上游合同不得生成本方应收")
    private Long contractId;

    @Schema(description = "合同内期次编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同内期次编号")
    private Integer installmentNo;

    @Schema(description = "应收款项名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("应收款项名称")
    private String name;

    @Schema(description = "预计付款主体")
    @ExcelProperty("预计付款主体")
    private Long payerPartyId;

    @Schema(description = "本期应收金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("本期应收金额")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("币种")
    private String currency;

    @Schema(description = "触发依据", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "触发依据", converter = DictConvert.class)
    @DictFormat("channel_receivable_plan_trigger_type")
    private String triggerType;

    @Schema(description = "关联验收记录，非验收条件可为空")
    @ExcelProperty("关联验收记录，非验收条件可为空")
    private Long acceptanceId;

    @Schema(description = "付款触发条件描述")
    @ExcelProperty("付款触发条件描述")
    private String triggerDescription;

    @Schema(description = "到期日，条件未触发时可为空")
    @ExcelProperty("到期日，条件未触发时可为空")
    private LocalDate dueDate;

    @Schema(description = "账期天数")
    @ExcelProperty("账期天数")
    private Integer paymentTermDays;

    private String planKind;

    private Integer warrantyDays;

    @Schema(description = "计划状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "计划状态", converter = DictConvert.class)
    @DictFormat("channel_receivable_plan_status")
    private String status;

    @Schema(description = "催收负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("催收负责人")
    private Long ownerUserId;

    @Schema(description = "来源合同金额调整单")
    @ExcelProperty("来源合同金额调整单")
    private Long adjustmentId;

    @Schema(description = "应收备注")
    @ExcelProperty("应收备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    private BigDecimal invoicedAmount;
    private BigDecimal allocatedAmount;
    private BigDecimal deductedAmount;
}
