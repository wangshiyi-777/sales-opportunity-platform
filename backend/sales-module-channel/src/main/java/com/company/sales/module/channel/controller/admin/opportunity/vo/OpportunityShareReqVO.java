package com.company.sales.module.channel.controller.admin.opportunity.vo;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class OpportunityShareReqVO {
    @NotNull @Positive
    private Long opportunityId;
    @NotNull @Min(0)
    private Integer lockVersion;
    @NotNull @Positive
    private Long userId;
    @NotBlank
    private String accessLevel;
}
