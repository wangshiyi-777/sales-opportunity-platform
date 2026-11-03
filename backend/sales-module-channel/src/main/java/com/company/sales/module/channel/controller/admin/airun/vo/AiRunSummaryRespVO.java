package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 调用概览 Response VO")
@Data
public class AiRunSummaryRespVO {

    @Schema(description = "今日调用次数")
    private Long todayCount;

    @Schema(description = "今日消耗 token（输入 + 输出）")
    private Long todayTokens;

    @Schema(description = "今日失败次数")
    private Long todayFailed;

    @Schema(description = "近 7 天日均 token")
    private Long weekAvgTokens;

}
