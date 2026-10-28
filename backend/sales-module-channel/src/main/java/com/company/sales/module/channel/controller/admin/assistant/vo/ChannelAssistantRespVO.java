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

    @Schema(description = "内容来源：ai 模型生成 / rules 规则兜底")
    private String source;

    @Schema(description = "走规则兜底时的原因（中文）")
    private String fallbackReason;

}
