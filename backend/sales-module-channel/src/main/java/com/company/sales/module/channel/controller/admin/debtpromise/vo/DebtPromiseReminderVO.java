package com.company.sales.module.channel.controller.admin.debtpromise.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 还款承诺到期提醒")
@Data
public class DebtPromiseReminderVO {

    private Long id;

    private Long channelPartyId;

    private String channelName;

    private String contactName;

    private BigDecimal amount;

    private LocalDate promisedDate;

    @Schema(description = "距承诺日期还有几天，负数为已过期")
    private Long daysLeft;

    @Schema(description = "due_soon 三天内到期、due_today 今天到期、overdue 已逾期")
    private String remindKind;

    private Boolean written;

    private String source;
}
