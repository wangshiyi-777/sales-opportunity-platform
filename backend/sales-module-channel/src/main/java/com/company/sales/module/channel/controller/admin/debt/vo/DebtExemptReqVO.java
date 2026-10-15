package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 设置或取消「不计欠款」")
@Data
public class DebtExemptReqVO {

    @NotNull(message = "商机不能为空")
    private Long opportunityId;

    @NotNull(message = "请说明是否不计欠款")
    private Boolean exempt;

    @Schema(description = "不计欠款原因，标记时必填")
    @Size(max = 200, message = "原因不能超过 200 字")
    private String reason;
}
