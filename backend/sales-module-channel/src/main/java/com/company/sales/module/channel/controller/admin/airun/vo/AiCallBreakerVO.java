package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 处于熔断的模型 Response VO")
@Data
public class AiCallBreakerVO {

    @Schema(description = "模型编号")
    private Long modelId;

    @Schema(description = "模型名")
    private String modelName;

    @Schema(description = "状态：open 已熔断")
    private String state;

    @Schema(description = "熔断原因分类（NO_BALANCE/AUTH/RATE_LIMIT 等，页面翻成人话）")
    private String failKind;

    @Schema(description = "原因说明")
    private String reason;

    @Schema(description = "开始熔断时间")
    private LocalDateTime startedTime;

}
