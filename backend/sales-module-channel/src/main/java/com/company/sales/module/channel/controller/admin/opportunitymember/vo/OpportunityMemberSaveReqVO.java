package com.company.sales.module.channel.controller.admin.opportunitymember.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 商机协作成员授权新增/修改 Request VO")
@Data
public class OpportunityMemberSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "协作用户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "协作用户编号不能为空")
    private Long userId;

    @Schema(description = "访问级别：read只读、write编辑", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "访问级别：read只读、write编辑不能为空")
    @Size(max = 16, message = "访问级别：read只读、write编辑长度超限")
    private String accessLevel;

    @Schema(description = "授权人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "授权人不能为空")
    private Long grantedBy;

    @Schema(description = "授权时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "授权时间不能为空")
    private LocalDateTime grantedTime;

}
