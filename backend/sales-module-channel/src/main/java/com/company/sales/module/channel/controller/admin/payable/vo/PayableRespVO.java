package com.company.sales.module.channel.controller.admin.payable.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 背靠背应付 Response VO")
@Data
public class PayableRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "关联商机编号")
    private Long opportunityId;
    @Schema(description = "商机名称")
    private String opportunityName;
    @Schema(description = "关联本方合同编号")
    private Long contractId;
    @Schema(description = "合同名称")
    private String contractName;
    @Schema(description = "收款方")
    private String payee;
    @Schema(description = "应付金额")
    private BigDecimal amount;
    @Schema(description = "约定付款日")
    private LocalDate dueDate;
    @Schema(description = "状态：open 待付、paid 已付")
    private String status;
    @Schema(description = "实际付款日")
    private LocalDate paidDate;
    @Schema(description = "备注")
    private String remark;

    @Schema(description = "关联商机已确认回款额")
    private BigDecimal receivedAmount;
    @Schema(description = "回款是否已覆盖本笔应付（true 表示可付款）")
    private Boolean covered;

    private Boolean conditionMet;
    private Boolean cashSufficient;
    private BigDecimal availableCashPool;
    private BigDecimal cashShortfall;
    private Long linkedReceivablePlanId;
    /** 关联的收款期次已经收清、这笔还挂着待付时的提示；没有就不给 */
    private String linkWarning;
    private String costCategory;
    private String inputInvoiceStatus;
    private BigDecimal inputTaxRate;
    private String inputInvoiceNo;
    private String fileIds;

    @Schema(description = "并发版本：修改时回传，后端据此防止后写覆盖")
    private Integer lockVersion;
}
