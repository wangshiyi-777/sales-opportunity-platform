package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 电信还款记录")
@Data
public class DebtRepaymentRespVO {
    private Long id;
    private Long channelPartyId;
    private String channelPartyName;
    private BigDecimal amount;
    private LocalDate repaidDate;
    private String repayKind;
    private Long offsetOpportunityId;
    private String offsetOpportunityName;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
}
