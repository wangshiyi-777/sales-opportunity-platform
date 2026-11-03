package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/**
 * 按本方合同签约日排里程碑计划日期。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 里程碑排期 Request VO")
@Data
public class MilestoneScheduleReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目编号不能为空")
    @Positive(message = "项目编号必须为正数")
    private Long projectId;

}
