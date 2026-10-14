package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 采纳沟通纪要生成需求草稿 Request VO")
@Data
public class ChannelAdoptRequirementReqVO {

    @Schema(description = "AI 运行编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "AI 运行编号不能为空")
    private Long runId;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "采纳的需求/问题（人工确认后可编辑）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "采纳内容不能为空")
    private List<Item> items;

    @Data
    public static class Item {
        /** requirement 需求 / question 待确认问题 */
        private String kind;
        private String title;
        private String content;
    }
}
