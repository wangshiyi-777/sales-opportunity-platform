package com.company.sales.module.channel.controller.admin.receiptallocation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 到账与应收计划核销新增/修改 Request VO")
@Data
public class ReceiptAllocationSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "已确认到账流水编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "已确认到账流水编号不能为空")
    private Long receiptId;

    @Schema(description = "应收计划编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "应收计划编号不能为空")
    private Long receivablePlanId;

    @Schema(description = "本次核销金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "本次核销金额不能为空")
    private BigDecimal amount;

    @Schema(description = "状态：active有效、reversed已冲销", requiredMode = Schema.RequiredMode.REQUIRED)
    @Size(max = 16, message = "状态：active有效、reversed已冲销长度超限")
    private String status;

    @Schema(description = "核销人", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long allocatedBy;

    @Schema(description = "核销时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime allocatedTime;

    @Schema(description = "冲销人")
    private Long reversedBy;

    @Schema(description = "冲销时间")
    private LocalDateTime reversedTime;

    @Schema(description = "冲销原因")
    @Size(max = 65535, message = "冲销原因长度超限")
    private String reversalReason;

    @Schema(description = "核销幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "核销幂等键不能为空")
    @Size(max = 100, message = "核销幂等键长度超限")
    private String requestKey;

}
