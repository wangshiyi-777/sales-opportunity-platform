package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 留存利润手工记录（支出或补记）")
@Data
public class RetainedEntrySaveReqVO {

    @Schema(description = "渠道（电信），为空表示未指定")
    private Long channelPartyId;

    @Schema(description = "关联项目，可空")
    private Long opportunityId;

    @Schema(description = "in 补记留存、out 支出", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择支出或补记")
    private String direction;

    @Schema(description = "金额（元）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "金额不能为空")
    private BigDecimal amount;

    @Schema(description = "日期，默认今天")
    private LocalDate occurredDate;

    @Schema(description = "用途，如商务费")
    @Size(max = 200)
    private String purpose;

    @Schema(description = "原话或依据")
    @Size(max = 1000)
    private String source;

    @Schema(description = "幂等键，可空")
    @Size(max = 100)
    private String requestKey;
}
