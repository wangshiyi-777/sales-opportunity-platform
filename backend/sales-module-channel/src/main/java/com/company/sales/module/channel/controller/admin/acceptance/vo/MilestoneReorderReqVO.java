package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 里程碑拖动排序：按 ids 数组顺序写 sort_no。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 里程碑排序 Request VO")
@Data
public class MilestoneReorderReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目编号不能为空")
    @Positive(message = "项目编号必须为正数")
    private Long projectId;

    @Schema(description = "按新顺序排列的里程碑编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "里程碑编号不能为空")
    private List<Long> ids;

}
