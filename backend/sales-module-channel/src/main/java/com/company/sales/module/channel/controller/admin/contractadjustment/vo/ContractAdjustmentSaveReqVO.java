package com.company.sales.module.channel.controller.admin.contractadjustment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 合同金额调整确认记录新增/修改 Request VO")
@Data
public class ContractAdjustmentSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "来源项目变更编号")
    private Long changeId;

    @Schema(description = "调整单编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "调整单编码不能为空")
    @Size(max = 64, message = "调整单编码长度超限")
    private String code;

    @Schema(description = "合同增减额，允许负数", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同增减额，允许负数不能为空")
    private BigDecimal amountDelta;

    @Schema(description = "调整原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "调整原因不能为空")
    @Size(max = 65535, message = "调整原因长度超限")
    private String reason;

    @Schema(description = "状态：draft、confirmed、void", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态：draft、confirmed、void不能为空")
    @Size(max = 16, message = "状态：draft、confirmed、void长度超限")
    private String status;

    @Schema(description = "确认内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "补充协议或其他确认依据")
    @Size(max = 65535, message = "补充协议或其他确认依据长度超限")
    private String confirmationEvidence;

    @Schema(description = "调整依据附件编号数组")
    private String attachmentFileIds;

}
