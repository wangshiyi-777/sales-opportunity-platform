package com.company.sales.module.channel.controller.admin.contract.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ContractRelationLinkReqVO {
    @NotNull
    @Positive
    private Long upstreamContractId;
    @NotNull
    @Positive
    private Long ownContractId;
    @Size(max = 65535)
    private String remark;
}
