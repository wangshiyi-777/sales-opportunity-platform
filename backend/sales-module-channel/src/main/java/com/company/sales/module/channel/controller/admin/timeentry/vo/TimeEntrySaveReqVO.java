package com.company.sales.module.channel.controller.admin.timeentry.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 时间投入 新增 Request VO")
@Data
public class TimeEntrySaveReqVO {

    @Schema(description = "用户编号，为空取当前登录用户")
    private Long userId;

    @Schema(description = "周起始日（周一），为空取本周一")
    private LocalDate weekStart;

    @Schema(description = "投入小时数", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "投入小时数不能为空")
    private BigDecimal hours;

    @Schema(description = "类别：follow_up 跟进、bid 投标、delivery 交付、collection 催款、internal 内部、other 其他",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类别不能为空")
    private String category;

    @Schema(description = "备注")
    private String remark;
}
