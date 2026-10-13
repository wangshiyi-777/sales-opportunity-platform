package com.company.sales.module.channel.controller.admin.solutionitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;

@Schema(description = "管理后台 - 版本化功能清单明细 Response VO")
@Data
@ExcelIgnoreUnannotated
public class SolutionItemRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "方案版本编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("方案版本编号")
    private Long solutionVersionId;

    @Schema(description = "来源需求编号")
    @ExcelProperty("来源需求编号")
    private Long requirementId;

    @Schema(description = "版本内明细序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("版本内明细序号")
    private Integer itemNo;

    @Schema(description = "功能模块名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("功能模块名称")
    private String moduleName;

    @Schema(description = "功能名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("功能名称")
    private String name;

    @Schema(description = "范围描述快照")
    @ExcelProperty("范围描述快照")
    private String description;

    @Schema(description = "验收标准快照")
    @ExcelProperty("验收标准快照")
    private String acceptanceCriteria;

    @Schema(description = "预估人天，未知为空")
    @ExcelProperty("预估人天，未知为空")
    private BigDecimal estimatedDays;

    @Schema(description = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
