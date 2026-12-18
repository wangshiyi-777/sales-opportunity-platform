package com.company.sales.module.channel.controller.admin.payable.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 背靠背应付 新增/修改 Request VO")
@Data
public class PayableSaveReqVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "关联商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "关联商机不能为空")
    private Long opportunityId;

    @Schema(description = "关联本方合同编号")
    private Long contractId;

    @Schema(description = "收款方", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "收款方不能为空")
    private String payee;

    @Schema(description = "应付金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "应付金额不能为空")
    private BigDecimal amount;

    @Schema(description = "约定付款日")
    private LocalDate dueDate;

    @Schema(description = "状态：open 待付、paid 已付，默认 open")
    private String status;

    @Schema(description = "实际付款日")
    private LocalDate paidDate;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "登记幂等键：同一次录入重复提交用同一个值，可不传（服务端自动生成）")
    private String requestKey;

    private Boolean allowAdvanceFunding;
    private Long linkedReceivablePlanId;
    private String costCategory;
    private String inputInvoiceStatus;
    private BigDecimal inputTaxRate;
    private String inputInvoiceNo;
    private String fileIds;

    @Schema(description = "并发版本：编辑打开时回传，后端据此防止后写覆盖；不传则取库里当前版本")
    private Integer lockVersion;
}
