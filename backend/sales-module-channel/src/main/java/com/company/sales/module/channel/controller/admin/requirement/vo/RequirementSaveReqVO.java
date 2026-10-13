package com.company.sales.module.channel.controller.admin.requirement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 需求与待确认问题新增/修改 Request VO")
@Data
public class RequirementSaveReqVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "来源沟通记录")
    private Long followUpId;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类型不能为空")
    @Size(max = 16, message = "类型长度超限")
    private String kind;

    @Schema(description = "需求或问题标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "需求或问题标题不能为空")
    @Size(max = 200, message = "需求或问题标题长度超限")
    private String title;

    @Schema(description = "详细内容")
    private String content;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "确认负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "确认负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "录入确认结果的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "确认依据或答复")
    @Size(max = 65535, message = "确认依据或答复长度超限")
    private String confirmationEvidence;

    @Schema(description = "确认附件编号数组")
    private String attachmentFileIds;

}
