package com.company.sales.module.channel.controller.admin.projectscope.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 已确认交付范围快照 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ProjectScopeRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "交付项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("交付项目编号")
    private Long projectId;

    @Schema(description = "来源", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "来源", converter = DictConvert.class)
    @DictFormat("channel_project_scope_source_type")
    private String sourceType;

    @Schema(description = "来源功能或变更明细编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("来源功能或变更明细编号")
    private Long sourceItemId;

    @Schema(description = "确认功能名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("确认功能名称快照")
    private String name;

    @Schema(description = "确认范围快照")
    @ExcelProperty("确认范围快照")
    private String description;

    @Schema(description = "验收标准快照")
    @ExcelProperty("验收标准快照")
    private String acceptanceCriteria;

    @Schema(description = "状态：active有效、removed经确认移除", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态：active有效、removed经确认移除", converter = DictConvert.class)
    @DictFormat("channel_project_scope_status")
    private String status;

    @Schema(description = "确认录入用户", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("确认录入用户")
    private Long confirmedBy;

    @Schema(description = "范围确认时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("范围确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
