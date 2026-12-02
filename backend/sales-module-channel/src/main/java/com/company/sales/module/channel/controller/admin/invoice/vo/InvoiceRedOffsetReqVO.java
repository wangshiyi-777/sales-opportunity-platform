package com.company.sales.module.channel.controller.admin.invoice.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceRedOffsetReqVO(
        @NotNull Long invoiceId, @NotNull BigDecimal amount, @NotBlank @Size(max = 100) String requestKey,
        @NotBlank @Size(max = 64) String invoiceNo, @NotNull LocalDate issuedDate,
        @NotBlank @Size(max = 500) String reason, @Valid List<InvoiceSaveReqVO.Allocation> allocations) {}
