package com.company.sales.module.channel.controller.admin.common.vo;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class ChannelIdVersionReqVO {
    @NotNull
    @Positive
    private Long id;
    @NotNull
    @Min(0)
    private Integer lockVersion;
}
