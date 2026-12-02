package com.company.sales.module.channel.controller.admin.common.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 金额口径汇总（看板/商机概览/移动端统一口径）")
@Data
public class ChannelAmountSummaryVO {

    @Schema(description = "渠道/客户合同额：上游合同已签署/已终止的有效金额（含已确认调整）")
    private BigDecimal upstreamContractAmount;

    @Schema(description = "本方合同额：本方合同已签署/已终止的有效金额（含已确认调整）")
    private BigDecimal ownContractAmount;

    @Schema(description = "待签本方合同数（草稿/待签）")
    private Long pendingOwnContractCount;

    @Schema(description = "待签本方合同中已填金额合计；金额未填的只计入数量")
    private BigDecimal pendingOwnContractAmount;

    @Schema(description = "应收合计（有效应收计划）")
    private BigDecimal receivableAmount;

    @Schema(description = "已收合计（有效核销）")
    private BigDecimal receivedAmount;

    private BigDecimal deductedAmount;

    @Schema(description = "未收 = 本方合同额 - 已收（含未排计划部分）")
    private BigDecimal unpaidAmount;

    @Schema(description = "逾期未收")
    private BigDecimal overdueAmount;

    @Schema(description = "本方合同额中尚未排入应收计划的部分")
    private BigDecimal unplannedAmount;

    @Schema(description = "已开票金额（已开具，不含待开与作废）")
    private BigDecimal invoicedAmount;

    @Schema(description = "已签本方合同中尚未开票的金额")
    private BigDecimal uninvoicedAmount;

    @Schema(description = "已开票但尚未收款的金额（按应收计划逐期计算后合计）")
    private BigDecimal invoicedUnreceivedAmount;

}
