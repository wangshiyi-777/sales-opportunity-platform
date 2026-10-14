package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "移动端 - AI 对话响应")
@Data
public class ChannelMobileChatRespVO {

    @Schema(description = "识别到的意图")
    private String intent;

    @Schema(description = "回复文本")
    private String reply;

    @Schema(description = "结构化结果（项目列表/金额汇总等，视意图而定）")
    private Object data;

    @Schema(description = "建议的后续快捷指令")
    private List<String> suggestions;

}
