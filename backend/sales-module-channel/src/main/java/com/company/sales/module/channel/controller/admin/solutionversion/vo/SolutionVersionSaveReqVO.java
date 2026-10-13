package com.company.sales.module.channel.controller.admin.solutionversion.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 方案及功能清单版本新增/修改 Request VO")
@Data
public class SolutionVersionSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "商机内方案版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机内方案版本号不能为空")
    private Integer versionNo;

    @Schema(description = "方案标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "方案标题不能为空")
    @Size(max = 200, message = "方案标题长度超限")
    private String title;

    @Schema(description = "方案正文")
    private String content;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 16, message = "状态长度超限")
    private String status;

    @Schema(description = "对外发送时间")
    private LocalDateTime sentTime;

    @Schema(description = "反馈截止时间")
    private LocalDateTime feedbackDueTime;

    @Schema(description = "录入确认的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "确认依据")
    @Size(max = 65535, message = "确认依据长度超限")
    private String confirmationEvidence;

    @Schema(description = "方案及确认附件编号数组")
    private String attachmentFileIds;

}
