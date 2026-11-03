package com.company.sales.module.channel.controller.admin.milestonetemplate.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 里程碑模板 Response VO")
@Data
public class MilestoneTemplateRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "标准交付")
    private String name;

    @Schema(description = "步骤数组：[{\"name\":\"需求设计\",\"days\":5}]，最后一步为终验", requiredMode = Schema.RequiredMode.REQUIRED)
    private Object steps;

    @Schema(description = "是否默认模板", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean isDefault;

    @Schema(description = "说明", example = "需求设计 → 开发 → 测试 → 试运行 → 终验")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
