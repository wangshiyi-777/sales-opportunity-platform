package com.company.sales.module.channel.controller.admin.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 实际到账流水新增/修改 Request VO")
@Data
public class ReceiptSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号，首期一笔到账只核销同一商机款项", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号，首期一笔到账只核销同一商机款项不能为空")
    private Long opportunityId;

    @Schema(description = "到账记录编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "到账记录编码不能为空")
    @Size(max = 64, message = "到账记录编码长度超限")
    private String code;

    @Schema(description = "录入或导入幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "录入或导入幂等键不能为空")
    @Size(max = 100, message = "录入或导入幂等键长度超限")
    private String requestKey;

    @Schema(description = "实际付款主体", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "实际付款主体不能为空")
    private Long payerPartyId;

    @Schema(description = "实际到账金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "实际到账金额不能为空")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "币种不能为空")
    @Size(max = 3, message = "币种长度超限")
    private String currency;

    @Schema(description = "实际到账时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "实际到账时间不能为空")
    private LocalDateTime receivedTime;

    @Schema(description = "银行交易参考号")
    @Size(max = 100, message = "银行交易参考号长度超限")
    private String bankReference;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "到账核验用户")
    private Long confirmedBy;

    @Schema(description = "到账核验时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "到账凭证附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "到账备注")
    @Size(max = 65535, message = "到账备注长度超限")
    private String remark;

}
