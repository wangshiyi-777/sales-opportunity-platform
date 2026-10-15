package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Schema(description = "管理后台 - 业务助手一次待确认（同一回复里可能有多个写操作）")
@Data
public class AgentPendingRespVO {

    private String runId;

    private String replyId;

    @Schema(description = "确认截止时间")
    private Instant expiresAt;

    private List<AgentToolCardVO> cards;
}
