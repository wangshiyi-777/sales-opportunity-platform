package com.company.sales.module.channel.controller.admin.opportunity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 商机业务链路状态（合同 → 开票 → 回款，仅本方合同口径）")
@Data
public class OpportunityChainStatusRespVO {

    @Schema(description = "商机编号")
    private Long opportunityId;

    @Schema(description = "链路阶段：no_contract 未建合同 / pending_sign 待签署 / signed 已签未开票 / invoicing 部分开票 / invoiced 已开票待回款 / receiving 回款中 / received 已回款")
    private String stage;

    @Schema(description = "已签署本方合同数")
    private Integer signedContractCount;

    @Schema(description = "草稿/待签本方合同数")
    private Integer pendingContractCount;

    @Schema(description = "已签合同有效金额")
    private BigDecimal contractAmount;

    @Schema(description = "已开票金额")
    private BigDecimal invoicedAmount;

    @Schema(description = "应收计划金额")
    private BigDecimal receivableAmount;

    @Schema(description = "已核销回款金额")
    private BigDecimal receivedAmount;

    @Schema(description = "逾期未收金额")
    private BigDecimal overdueAmount;
}
