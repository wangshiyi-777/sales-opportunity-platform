package com.company.sales.module.channel.controller.admin.receiptallocation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 到账与应收计划核销 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ReceiptAllocationRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "已确认到账流水编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("已确认到账流水编号")
    private Long receiptId;

    @Schema(description = "应收计划编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("应收计划编号")
    private Long receivablePlanId;

    @Schema(description = "本次核销金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("本次核销金额")
    private BigDecimal amount;

    @Schema(description = "状态：active有效、reversed已冲销", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态：active有效、reversed已冲销", converter = DictConvert.class)
    @DictFormat("channel_receipt_allocation_status")
    private String status;

    @Schema(description = "核销人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("核销人")
    private Long allocatedBy;

    @Schema(description = "核销时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("核销时间")
    private LocalDateTime allocatedTime;

    @Schema(description = "冲销人")
    @ExcelProperty("冲销人")
    private Long reversedBy;

    @Schema(description = "冲销时间")
    @ExcelProperty("冲销时间")
    private LocalDateTime reversedTime;

    @Schema(description = "冲销原因")
    @ExcelProperty("冲销原因")
    private String reversalReason;

    @Schema(description = "核销幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("核销幂等键")
    private String requestKey;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
