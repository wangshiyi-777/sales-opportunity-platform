package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 回款计划逾期与缺约定日统计（F-25）")
@Data
public class ReceivableLedgerPlanStatsRespVO {

    @Schema(description = "真实逾期金额：有到期日、已过期、仍有未核销余额")
    private BigDecimal overdueAmount;

    @Schema(description = "真实逾期的应收期数")
    private Integer overdueCount;

    @Schema(description = "没定收款日的金额：due_date 为空、仍有未核销余额（无法自动判断逾期，需人补日期）")
    private BigDecimal noDueAmount;

    @Schema(description = "没定收款日的应收期数")
    private Integer noDueCount;

    @Schema(description = "有效应收计划总期数")
    private Integer planCount;
}
