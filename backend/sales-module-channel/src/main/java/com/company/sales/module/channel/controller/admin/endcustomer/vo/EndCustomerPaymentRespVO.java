package com.company.sales.module.channel.controller.admin.endcustomer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 最终客户回款 Response VO")
@Data
public class EndCustomerPaymentRespVO {

    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private LocalDate payDate;
    private BigDecimal amount;
    private String source;
    private String remark;
    private String fileIds;
    private String creator;
    private LocalDateTime createTime;
}
