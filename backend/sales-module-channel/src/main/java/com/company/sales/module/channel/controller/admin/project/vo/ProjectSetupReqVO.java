package com.company.sales.module.channel.controller.admin.project.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ProjectSetupReqVO(
        @NotNull Long opportunityId, @NotNull Long ownContractId, @NotNull Long ownerUserId, boolean needDev,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal budgetManDays,
        Long milestoneTemplateId, @Valid @Size(max = 50) List<Step> steps,
        LocalDate baseDate, @NotBlank @Size(max = 1000) String paymentHandoverNote) {

    public record Step(@NotBlank @Size(max = 200) String name, @Min(0) @Max(3650) Integer days) {}
}
