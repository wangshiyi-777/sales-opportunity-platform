package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/**
 * 开始里程碑。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 开始里程碑 Request VO")
@Data
public class MilestoneStartReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    @Positive(message = "编号必须为正数")
    private Long id;

}
