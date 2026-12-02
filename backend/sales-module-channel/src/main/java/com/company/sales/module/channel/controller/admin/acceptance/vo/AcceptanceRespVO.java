package com.company.sales.module.channel.controller.admin.acceptance.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 项目验收记录 Response VO")
@Data
@ExcelIgnoreUnannotated
public class AcceptanceRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("项目编号")
    private Long projectId;

    @Schema(description = "里程碑或验收名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("里程碑或验收名称")
    private String name;

    @Schema(description = "类型：milestone阶段、final最终", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "类型：milestone阶段、final最终", converter = DictConvert.class)
    @DictFormat("channel_acceptance_kind")
    private String kind;

    @Schema(description = "同项目内排序，越小越靠前")
    @ExcelProperty("排序")
    private Integer sortNo;

    @Schema(description = "状态：not_started未开始、in_progress进行中、passed已完成", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态：not_started未开始、in_progress进行中、passed已完成", converter = DictConvert.class)
    @DictFormat("channel_acceptance_status")
    private String status;

    @Schema(description = "计划验收日期")
    @ExcelProperty("计划验收日期")
    private LocalDate plannedDate;

    @Schema(description = "相对本方合同签订日的累计天数")
    @ExcelProperty("相对签约日天数")
    private Integer offsetDays;

    private Boolean linkedToReceivable;

    @Schema(description = "实际验收时间")
    @ExcelProperty("实际验收时间")
    private LocalDateTime completedTime;

    @Schema(description = "录入验收用户")
    @ExcelProperty("录入验收用户")
    private Long confirmedBy;

    @Schema(description = "客户验收联系人")
    @ExcelProperty("客户验收联系人")
    private Long confirmedContactId;

    @Schema(description = "验收结论或待整改项")
    @ExcelProperty("验收结论或待整改项")
    private String result;

    @Schema(description = "验收附件编号数组")
    @ExcelProperty("验收附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
