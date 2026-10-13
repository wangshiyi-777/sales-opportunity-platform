package com.company.sales.module.channel.controller.admin.contract.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class ContractPartyLinkReqVO {
    @NotNull
    @jakarta.validation.constraints.Min(0)
    private Integer lockVersion;
    @NotNull
    @Positive
    private Long contractId;
    @NotNull
    @Positive
    private Long partyId;
    @NotBlank
    private String role;
    private Long contactId;
}
