package com.company.sales.module.channel.controller.admin.project.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 交付项目 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ProjectRespVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "来源商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("来源商机编号")
    private Long opportunityId;

    @Schema(description = "本方合同，可先交付后签署")
    @ExcelProperty("本方合同，可先交付后签署")
    private Long ownContractId;

    @Schema(description = "已确认的基线方案版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("已确认的基线方案版本")
    private Long baselineSolutionVersionId;

    @Schema(description = "项目编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("项目编码")
    private String code;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("项目名称")
    private String name;

    @Schema(description = "交付负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("交付负责人")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_project_status")
    private String status;

    @Schema(description = "计划开始日期")
    @ExcelProperty("计划开始日期")
    private LocalDate plannedStartDate;

    @Schema(description = "计划结束日期")
    @ExcelProperty("计划结束日期")
    private LocalDate plannedEndDate;

    @Schema(description = "实际开始日期")
    @ExcelProperty("实际开始日期")
    private LocalDate actualStartDate;

    @Schema(description = "实际结束日期")
    @ExcelProperty("实际结束日期")
    private LocalDate actualEndDate;

    @Schema(description = "项目备注")
    @ExcelProperty("项目备注")
    private String remark;

    @Schema(description = "预算人天（立项派单时填写，成本核算按它折算）")
    private java.math.BigDecimal budgetManDays;

    @Schema(description = "付款条款交接说明（立项派单时填写的原话：按什么节奏收钱）")
    private String paymentHandoverNote;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
