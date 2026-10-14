package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 业务助手对话请求")
@Data
public class AgentChatReqVO {

    @Schema(description = "用户本轮消息", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "消息不能为空")
    @Size(max = 4000, message = "消息不能超过 4000 字")
    private String message;

    @Schema(description = "当前关联的商机（如在商机详情页打开助手）")
    private Long opportunityId;

    @Schema(description = "最近几轮对话（仅作上下文参考，最多 12 条）")
    @Size(max = 12, message = "对话历史最多 12 条")
    @Valid
    private List<Turn> history;

    @Schema(description = "对话轮次")
    @Data
    public static class Turn {
        @Schema(description = "user 或 assistant")
        private String role;
        @Schema(description = "内容")
        @Size(max = 4000, message = "单条历史不能超过 4000 字")
        private String content;
    }
}
