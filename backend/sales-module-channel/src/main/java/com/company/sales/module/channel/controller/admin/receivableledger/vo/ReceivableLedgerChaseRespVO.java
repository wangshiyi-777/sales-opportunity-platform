package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 回款台账单行「一键催办」草稿：只读、不落库。
 *
 * <p>所有数字都取自台账真实口径（应收计划 / 到账核销 / 合同调整），
 * 文字只负责把「该付多少钱、逾期几天、发票号多少」拼成一段能直接发微信的话。
 * 是否发送、何时记催款日志，仍由人工点确认后决定（taste.md 第 4 条）。
 */
@Schema(description = "管理后台 - 回款单行催办草稿 Response VO（只读，不落库）")
@Data
public class ReceivableLedgerChaseRespVO {

    private Long contractId;
    private Long opportunityId;
    private String opportunityName;
    private String channelName;
    /** 对接人：取渠道主联系人，没有则空 */
    private String contactName;
    /** 对接人电话：发话术前核对找对人，没有则空 */
    private String contactPhone;
    /** 本方合同编号（给人看的 code，不是主键） */
    private String contractCode;
    /** 距合同签署多少天；未签为 null */
    private Integer signedDays;
    /** 合同总额（有效金额，含已确认调整） */
    private BigDecimal contractAmount;
    /** 已核销到账 */
    private BigDecimal receivedAmount;
    /** 还差多少（合同额 − 已收 − 已批准扣减的下限 0） */
    private BigDecimal remainingAmount;
    /** overdue 逾期、due_soon 临期未到期、arrears 已开票未到期未收、signed_not_invoiced 签了未开票 */
    private String kind;

    @Schema(description = "这次要催的金额（元）")
    private BigDecimal amount;
    @Schema(description = "本次催办覆盖的应收期次名称，如「首款」「初验款」")
    private List<String> installments;
    @Schema(description = "最早到期日")
    private LocalDate earliestDue;
    @Schema(description = "最早一期逾期天数；未到期为负数，表示还有几天到期")
    private Integer overdueDays;
    @Schema(description = "本单已开票但还没收到的发票号，空表示尚未开票")
    private List<String> invoiceNos;
    @Schema(description = "上次还款承诺日（渠道级），没有为 null")
    private LocalDate lastPromiseDate;
    @Schema(description = "距上次催款沟通天数；从未沟通过为 null")
    private Integer daysSinceLastLog;

    @Schema(description = "可直接复制发微信的催办话术")
    private String text;
}
