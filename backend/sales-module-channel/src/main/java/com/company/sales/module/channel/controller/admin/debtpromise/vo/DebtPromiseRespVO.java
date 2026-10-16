package com.company.sales.module.channel.controller.admin.debtpromise.vo;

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

    @Schema(description = "承诺人")
    private String contactName;

    @Schema(description = "承诺金额（元），可为空")
    private BigDecimal amount;

    @Schema(description = "承诺日期（到期日）")
    private LocalDate promisedDate;

    @Schema(description = "做出承诺的日期")
    private LocalDate madeDate;

    @Schema(description = "是否书面")
    private Boolean written;

    @Schema(description = "原话或来源")
    private String source;

    @Schema(description = "附件（infra_file 编号 JSON 数组）")
    private String fileIds;

    @Schema(description = "open 待兑现、partial 部分兑现、fulfilled 已兑现、broken 未兑现、cancelled 取消")
    private String status;

    @Schema(description = "展示状态：在 status 基础上，过了承诺日期仍未兑现的为 overdue")
    private String displayStatus;

    private BigDecimal fulfilledAmount;

    private LocalDate fulfilledDate;

    @Schema(description = "距承诺日期还有几天，负数为已过期")
    private Long daysLeft;

    private String creator;
}
