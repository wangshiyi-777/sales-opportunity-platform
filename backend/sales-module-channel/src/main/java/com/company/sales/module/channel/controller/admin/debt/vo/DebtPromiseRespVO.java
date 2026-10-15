package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 还款承诺")
@Data
public class DebtPromiseRespVO {
    private Long id;
    private Long channelPartyId;
    private String channelName;
    private String contactName;
    private BigDecimal amount;
    private LocalDate promisedDate;
    private LocalDate madeDate;
    private Boolean written;
    private String source;
    private String fileIds;
    @Schema(description = "open 待兑现、partial 部分兑现、fulfilled 已兑现、broken 未兑现、cancelled 取消")
    private String status;
    @Schema(description = "展示状态：在 status 基础上，过了承诺日期仍未兑现的为 overdue")
    private String displayStatus;
    private BigDecimal fulfilledAmount;
    private LocalDate fulfilledDate;
    @Schema(description = "距承诺日期还有几天，负数为已过期")
    private Long daysLeft;
}
