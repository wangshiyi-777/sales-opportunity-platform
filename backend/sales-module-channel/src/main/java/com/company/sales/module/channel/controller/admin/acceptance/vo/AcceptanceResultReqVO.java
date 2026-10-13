package com.company.sales.module.channel.controller.admin.acceptance.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class AcceptanceResultReqVO {
    @NotNull
    @Positive
    private Long id;
    @NotBlank
    private String status;
    @NotBlank
    @Size(max = 65535)
    private String result;
    private Long confirmedContactId;
    private String attachmentFileIds;
    private LocalDate paymentDueDate;
}
