package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 回款台账一行（一份已签本方合同）")
@Data
public class ReceivableLedgerRespVO {

    private Long contractId;
    /** 本方合同编号（给人看的 code），对账时对着合同找单 */
    private String contractCode;
    /** 渠道主联系人姓名（有才返回），复制清单时可直接带上找谁 */
    private String contactName;
    /** 渠道主联系人电话（有才返回） */
    private String contactPhone;
    private Long opportunityId;
    private String opportunityName;
    private Long channelPartyId;
    private String channelName;

    @Schema(description = "合同额（有效金额，含合同调整）")
    private BigDecimal contractAmount;
    @Schema(description = "已开票")
    private BigDecimal invoiced;
    @Schema(description = "已收（已核销到账）")
    private BigDecimal received;
    private BigDecimal deducted;
    @Schema(description = "未开票 = 合同额 − 已开票")
    private BigDecimal uninvoiced;
    @Schema(description = "开票未收 = 已开票 − 已收")
    private BigDecimal invoicedUnreceived;
    @Schema(description = "逾期 = 到期已过、未核销完的应收")
    private BigDecimal overdue;

    @Schema(description = "signed_not_invoiced 签了未开票、invoiced_not_received 开票未收、overdue 逾期、settled 已收齐")
    private String stuckWhere;
    @Schema(description = "卡在这一步多少天")
    private Integer stuckDays;
    @Schema(description = "下一步操作：invoice 开票、receipt 登记到账、allocation 核销")
    private String nextAction;

    @Schema(description = "卡住起算日：逾期时是最早到期日，开票未收是最早一张发票的开票日，未开票是合同签署日")
    private LocalDate stuckSince;

    @Schema(description = "距上次催款（催款日志或跟进）多少天；从没催过为 null")
    private Integer daysSinceLastTouch;

    @Schema(description = "两件事撞在一起时先催哪个：earliest_due 逾期未收、receivable_due_soon 快到期、invoiced_not_received 开票未收、signed_not_invoiced 签了未开票；按发生先后取第一个")
    private String primaryAction;
    @Schema(description = "先催的那件事从哪天算起：逾期=最早到期日，快到期=到期日，开票未收=最早一张票的开票日，签了未开票=签约日")
    private java.time.LocalDate primarySince;
}
