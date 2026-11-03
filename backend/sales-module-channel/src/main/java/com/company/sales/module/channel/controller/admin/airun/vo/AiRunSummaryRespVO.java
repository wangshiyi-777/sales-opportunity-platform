package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 调用概览 Response VO（数字全部来自真实模型调用流水 channel_ai_call_log）")
@Data
public class AiRunSummaryRespVO {

    @Schema(description = "今日调用次数")
    private Long todayCount;

    @Schema(description = "今日消耗 token（输入 + 输出）")
    private Long todayTokens;

    @Schema(description = "今日失败次数（含被熔断拦截、未真正发出的调用）")
    private Long todayFailed;

    @Schema(description = "近 7 天日均 token")
    private Long weekAvgTokens;

    @Schema(description = "处于熔断的模型（空表示正常）")
    private List<AiCallBreakerVO> breakers;

}
