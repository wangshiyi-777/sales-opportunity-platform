package com.company.sales.module.channel.controller.admin.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 渠道业务助手结果")
@Data
public class ChannelAssistantRespVO {

    @Schema(description = "AI 运行编号（留痕）")
    private Long runId;

    @Schema(description = "助手编码")
    private String agentCode;

    @Schema(description = "生成内容")
    private String content;

    @Schema(description = "下一步动作/要点列表")
    private List<String> highlights;

    @Schema(description = "生成时间")
    private LocalDateTime generatedTime;

}
