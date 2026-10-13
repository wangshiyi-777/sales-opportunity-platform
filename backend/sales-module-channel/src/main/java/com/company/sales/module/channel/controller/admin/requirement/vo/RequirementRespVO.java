package com.company.sales.module.channel.controller.admin.requirement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 需求与待确认问题 Response VO")
@Data
@ExcelIgnoreUnannotated
public class RequirementRespVO {

    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "来源沟通记录")
    @ExcelProperty("来源沟通记录")
    private Long followUpId;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "类型", converter = DictConvert.class)
    @DictFormat("channel_requirement_kind")
    private String kind;

    @Schema(description = "需求或问题标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("需求或问题标题")
    private String title;

    @Schema(description = "详细内容")
    @ExcelProperty("详细内容")
    private String content;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_requirement_status")
    private String status;

    @Schema(description = "确认负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("确认负责人")
    private Long ownerUserId;

    @Schema(description = "录入确认结果的内部用户")
    @ExcelProperty("录入确认结果的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    @ExcelProperty("外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "确认依据或答复")
    @ExcelProperty("确认依据或答复")
    private String confirmationEvidence;

    @Schema(description = "确认附件编号数组")
    @ExcelProperty("确认附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
