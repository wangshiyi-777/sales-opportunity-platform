package com.company.sales.module.channel.controller.admin.followup.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 商机跟进记录新增/修改 Request VO")
@Data
public class FollowUpSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "跟进人", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long authorUserId;

    @Schema(description = "实际跟进时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "实际跟进时间不能为空")
    private LocalDateTime occurredTime;

    @Schema(description = "跟进方式编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "跟进方式编码不能为空")
    @Size(max = 32, message = "跟进方式编码长度超限")
    private String method;

    @Schema(description = "沟通联系人")
    private Long contactId;

    @Schema(description = "沟通内容及催办结果", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "沟通内容及催办结果不能为空")
    private String content;

    @Schema(description = "下一步动作")
    @Size(max = 1000, message = "下一步动作长度超限")
    private String nextAction;

    @Schema(description = "建议下次跟进时间")
    private LocalDateTime nextFollowUpTime;

    @Schema(description = "关联的催签或催收待办")
    private Long taskId;

    @Schema(description = "附件编号数组，关联infra_file")
    private String attachmentFileIds;

}
