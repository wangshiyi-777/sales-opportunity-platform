package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 方案助手结果")
@Data
public class ChannelSolutionDraftRespVO {

    @Schema(description = "AI 运行编号（留痕，采纳时回传）")
    private Long runId;

    @Schema(description = "方案标题")
    private String title;

    @Schema(description = "功能清单草稿")
    private List<Item> items;

    @Data
    public static class Item {
        private String moduleName;
        private String name;
        private String description;
    }
}
