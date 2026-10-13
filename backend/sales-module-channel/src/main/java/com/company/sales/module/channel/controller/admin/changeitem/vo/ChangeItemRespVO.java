package com.company.sales.module.channel.controller.admin.changeitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 项目变更明细 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ChangeItemRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "变更单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("变更单编号")
    private Long changeId;

    @Schema(description = "单内序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("单内序号")
    private Integer itemNo;

    @Schema(description = "动作", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "动作", converter = DictConvert.class)
    @DictFormat("channel_change_item_action")
    private String action;

    @Schema(description = "修改或移除的原交付范围编号")
    @ExcelProperty("修改或移除的原交付范围编号")
    private Long originalScopeId;

    @Schema(description = "变更后功能名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("变更后功能名称快照")
    private String name;

    @Schema(description = "变更范围描述")
    @ExcelProperty("变更范围描述")
    private String description;

    @Schema(description = "变更验收标准")
    @ExcelProperty("变更验收标准")
    private String acceptanceCriteria;

    @Schema(description = "人天增减评估")
    @ExcelProperty("人天增减评估")
    private BigDecimal estimatedDaysDelta;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
