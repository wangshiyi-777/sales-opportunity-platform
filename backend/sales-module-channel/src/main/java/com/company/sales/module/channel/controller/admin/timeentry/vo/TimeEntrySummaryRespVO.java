package com.company.sales.module.channel.controller.admin.timeentry.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 时间投入周汇总 Response VO")
@Data
public class TimeEntrySummaryRespVO {

    @Schema(description = "周起始日（周一）")
    private LocalDate weekStart;
    @Schema(description = "本周投入合计小时")
    private BigDecimal totalHours;
    @Schema(description = "本周回款额（已确认到账）")
    private BigDecimal receivedAmount;
    @Schema(description = "粗略回报 = 本周回款额 / 本周投入小时，小时为 0 时为空")
    private BigDecimal returnPerHour;
    @Schema(description = "按类别的小时数")
    private List<CategoryHours> byCategory;

    @Schema(description = "单个类别的小时数")
    @Data
    public static class CategoryHours {
        @Schema(description = "类别")
        private String category;
        @Schema(description = "小时数")
        private BigDecimal hours;
    }
}
