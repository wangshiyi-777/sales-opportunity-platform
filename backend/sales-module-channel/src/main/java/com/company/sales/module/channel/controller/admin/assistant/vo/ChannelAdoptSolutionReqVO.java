package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 采纳方案草稿 Request VO")
@Data
public class ChannelAdoptSolutionReqVO {

    @Schema(description = "AI 运行编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "AI 运行编号不能为空")
    private Long runId;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "方案标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "方案标题不能为空")
    private String title;

    @Schema(description = "功能清单（人工确认后可编辑）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "功能清单不能为空")
    private List<ChannelSolutionDraftRespVO.Item> items;

}
