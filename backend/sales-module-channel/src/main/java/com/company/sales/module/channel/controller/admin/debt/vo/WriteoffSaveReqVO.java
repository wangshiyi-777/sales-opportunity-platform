package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 坏账核销 新增 Request VO")
@Data
public class WriteoffSaveReqVO {

    @Schema(description = "渠道主体，可空（表示全部）")
    private Long channelPartyId;

    @Schema(description = "商机编号，可空（项目级核销）")
    private Long opportunityId;

    @Schema(description = "核销金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "核销金额不能为空")
    private BigDecimal amount;

    @Schema(description = "核销原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "核销原因不能为空")
    private String reason;

    @Schema(description = "审批说明")
    private String approveNote;

    @Schema(description = "核销日期")
    private LocalDate writeoffDate;

    @Schema(description = "说明材料编号 JSON 数组")
    private String fileIds;

    @Schema(description = "幂等键")
    private String requestKey;
}
