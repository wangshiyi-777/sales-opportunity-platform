package com.company.sales.module.channel.controller.admin.timeentry.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 时间投入 Response VO")
@Data
public class TimeEntryRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "用户编号")
    private Long userId;
    @Schema(description = "用户昵称")
    private String userName;
    @Schema(description = "周起始日（周一）")
    private LocalDate weekStart;
    @Schema(description = "投入小时数")
    private BigDecimal hours;
    @Schema(description = "类别")
    private String category;
    @Schema(description = "备注")
    private String remark;
}
