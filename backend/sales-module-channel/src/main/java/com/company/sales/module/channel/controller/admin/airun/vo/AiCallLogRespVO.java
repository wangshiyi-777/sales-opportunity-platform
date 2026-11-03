package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 模型调用流水 Response VO")
@Data
public class AiCallLogRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "调用方（repo_analysis/ai_review/assistant 等）")
    private String caller;

    @Schema(description = "对象类型")
    private String refType;

    @Schema(description = "对象编号")
    private Long refId;

    @Schema(description = "对象名称")
    private String refName;

    @Schema(description = "模型编号")
    private Long modelId;

    @Schema(description = "模型名")
    private String modelName;

    @Schema(description = "调用结果（succeeded/failed/blocked）")
    private String status;

    @Schema(description = "失败原因分类（NO_BALANCE/AUTH/RATE_LIMIT 等，页面翻成人话）")
    private String failKind;

    @Schema(description = "HTTP 状态码")
    private Integer httpStatus;

    @Schema(description = "失败原因（已打码）")
    private String errorMessage;

    @Schema(description = "第几次尝试")
    private Integer attempt;

    @Schema(description = "输入 token")
    private Integer inputTokens;

    @Schema(description = "输出 token")
    private Integer outputTokens;

    @Schema(description = "用量是否为估算")
    private Boolean tokensEstimated;

    @Schema(description = "耗时毫秒")
    private Long durationMs;

    @Schema(description = "开始时间")
    private LocalDateTime startedTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
