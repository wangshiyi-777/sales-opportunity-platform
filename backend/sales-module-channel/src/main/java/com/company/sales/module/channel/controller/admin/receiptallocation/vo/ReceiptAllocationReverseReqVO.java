package com.company.sales.module.channel.controller.admin.receiptallocation.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReceiptAllocationReverseReqVO {
    @NotNull
    @Positive
    private Long id;
    @NotBlank
    @Size(max = 1000)
    private String reason;
}
