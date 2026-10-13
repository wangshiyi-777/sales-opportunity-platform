package com.company.sales.module.channel.controller.admin.solutionversion.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 方案及功能清单版本 Response VO")
@Data
@ExcelIgnoreUnannotated
public class SolutionVersionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "商机内方案版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机内方案版本号")
    private Integer versionNo;

    @Schema(description = "方案标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("方案标题")
    private String title;

    @Schema(description = "方案正文")
    @ExcelProperty("方案正文")
    private String content;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_solution_version_status")
    private String status;

    @Schema(description = "对外发送时间")
    @ExcelProperty("对外发送时间")
    private LocalDateTime sentTime;

    @Schema(description = "反馈截止时间")
    @ExcelProperty("反馈截止时间")
    private LocalDateTime feedbackDueTime;

    @Schema(description = "录入确认的内部用户")
    @ExcelProperty("录入确认的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    @ExcelProperty("外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "确认依据")
    @ExcelProperty("确认依据")
    private String confirmationEvidence;

    @Schema(description = "方案及确认附件编号数组")
    @ExcelProperty("方案及确认附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
