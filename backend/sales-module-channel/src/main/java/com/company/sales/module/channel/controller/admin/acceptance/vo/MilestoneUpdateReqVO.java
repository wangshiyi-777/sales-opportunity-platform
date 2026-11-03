package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 里程碑改名 / 改计划日期 / 改排序。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 里程碑改名 / 改计划日期 / 改排序 Request VO")
@Data
public class MilestoneUpdateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    @Positive(message = "编号必须为正数")
    private Long id;

    @Schema(description = "里程碑名称")
    @Size(max = 200, message = "里程碑名称长度超限")
    private String name;

    @Schema(description = "计划验收日期")
    private LocalDate plannedDate;

    @Schema(description = "同项目内排序")
    private Integer sortNo;

}
