package com.company.sales.module.channel.controller.admin.change.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目需求变更单新增/修改 Request VO")
@Data
public class ChangeSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "变更单编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "变更单编码不能为空")
    @Size(max = 64, message = "变更单编码长度超限")
    private String code;

    @Schema(description = "变更标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "变更标题不能为空")
    @Size(max = 200, message = "变更标题长度超限")
    private String title;

    @Schema(description = "提出人对应联系人")
    private Long requestedContactId;

    @Schema(description = "提出时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "提出时间不能为空")
    private LocalDateTime requestedTime;

    @Schema(description = "评估负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "评估负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 32, message = "状态长度超限")
    private String status;

    @Schema(description = "变更需求说明", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "变更需求说明不能为空")
    private String description;

    @Schema(description = "范围、交期与依赖影响")
    @Size(max = 65535, message = "范围、交期与依赖影响长度超限")
    private String impactSummary;

    @Schema(description = "工期增减天数，未知为空")
    private Integer scheduleDeltaDays;

    @Schema(description = "我方成本增减评估")
    private BigDecimal ourCostDelta;

    @Schema(description = "我方结算报价增减评估")
    private BigDecimal settlementQuoteDelta;

    @Schema(description = "渠道对外报价增减，未知为空")
    private BigDecimal externalQuoteDelta;

    @Schema(description = "评估人")
    private Long assessedBy;

    @Schema(description = "评估完成时间")
    private LocalDateTime assessedTime;

    @Schema(description = "录入外部确认的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "客户确认依据")
    @Size(max = 65535, message = "客户确认依据长度超限")
    private String confirmationEvidence;

    @Schema(description = "变更及确认附件编号数组")
    private String attachmentFileIds;

    private BigDecimal estimatedManDays;
}
