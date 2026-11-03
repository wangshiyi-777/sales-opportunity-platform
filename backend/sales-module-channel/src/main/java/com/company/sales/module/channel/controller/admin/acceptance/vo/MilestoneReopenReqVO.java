package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 退回里程碑（终验没通过时记原因）。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 退回里程碑 Request VO")
@Data
public class MilestoneReopenReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    @Positive(message = "编号必须为正数")
    private Long id;

    @Schema(description = "退回原因 / 终验没通过的原因")
    @Size(max = 65535, message = "退回原因长度超限")
    private String reason;

}
