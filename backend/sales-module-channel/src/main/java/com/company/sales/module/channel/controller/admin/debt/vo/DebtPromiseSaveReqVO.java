package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 登记还款承诺")
@Data
public class DebtPromiseSaveReqVO {

    @Schema(description = "承诺还款的渠道")
    private Long channelPartyId;

    @Schema(description = "承诺人，如 王科长")
    @Size(max = 100)
    private String contactName;

    @Schema(description = "承诺金额（元），可为空（如「年底前处理」）")
    private BigDecimal amount;

    @Schema(description = "承诺还款日期（到期日）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "承诺日期不能为空")
    private LocalDate promisedDate;

    @Schema(description = "做出承诺的日期，默认今天")
    private LocalDate madeDate;

    @Schema(description = "是否书面（微信文字、邮件、函件算书面；电话、当面算口头）")
    private Boolean written;

    @Schema(description = "原话或来源")
    @Size(max = 1000)
    private String source;

    @Schema(description = "截图等附件（infra_file 编号 JSON 数组）")
    private String fileIds;

    @Size(max = 100)
    private String requestKey;
}
