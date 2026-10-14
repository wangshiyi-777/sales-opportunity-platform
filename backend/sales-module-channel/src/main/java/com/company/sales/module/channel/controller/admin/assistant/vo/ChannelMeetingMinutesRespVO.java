package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 沟通纪要助手结果")
@Data
public class ChannelMeetingMinutesRespVO {

    @Schema(description = "AI 运行编号（留痕，采纳时回传）")
    private Long runId;

    @Schema(description = "提取的需求")
    private List<Item> needs;

    @Schema(description = "待确认问题")
    private List<Item> questions;

    @Schema(description = "下一步动作")
    private List<String> nextActions;

    @Data
    public static class Item {
        private String title;
        private String content;
    }
}
