package com.company.sales.module.channel.controller.admin.milestonetemplate.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 里程碑模板新增/修改 Request VO")
@Data
public class MilestoneTemplateSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "标准交付")
    @NotEmpty(message = "模板名称不能为空")
    @Size(max = 100, message = "模板名称长度超限")
    private String name;

    @Schema(description = "步骤数组：[{\"name\":\"需求设计\",\"days\":5}]，最后一步为终验", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "步骤不能为空")
    private Object steps;

    @Schema(description = "是否默认模板", example = "true")
    private Boolean isDefault;

    @Schema(description = "说明", example = "需求设计 → 开发 → 测试 → 试运行 → 终验")
    @Size(max = 500, message = "说明长度超限")
    private String remark;

}
