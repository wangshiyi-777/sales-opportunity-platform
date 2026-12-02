package com.company.sales.module.channel.controller.admin.common.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "渠道业务状态操作")
public class ChannelStatusReqVO {
    @NotNull
    @Positive
    private Long id;
    @NotNull
    @Min(0)
    private Integer lockVersion;
    @NotBlank
    @Size(max = 32)
    private String status;
    @Size(max = 1000)
    private String reason;
    @Size(max = 65535)
    private String confirmationEvidence;
    private Long confirmedContactId;
    private LocalDate signedDate;
    private String attachmentFileIds;
    private java.time.LocalDateTime feedbackDueTime;
    private String settleMode;
    private java.math.BigDecimal settledAmount;
    private Boolean shiftSchedule;
    /** 丢单主因分类（price / relationship / budget / feature / schedule / other），阶段切到 lost 时必填 */
    @Size(max = 32)
    private String lostReasonCode;
}
