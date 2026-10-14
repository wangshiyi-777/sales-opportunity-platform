package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "移动端 - 项目进展")
@Data
public class ChannelMobileProjectVO {

    private Long id;
    private String code;
    private String name;
    private String opportunityName;
    private String status;
    private BigDecimal ownContractAmount;
    private BigDecimal receivableAmount;
    private BigDecimal receivedAmount;
    private BigDecimal unpaidAmount;

}
