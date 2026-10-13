package com.company.sales.module.channel.controller.admin.opportunityparty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 商机参与方与角色新增/修改 Request VO")
@Data
public class OpportunityPartySaveReqVO {

    @NotNull
    @Min(0)
    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "参与主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "参与主体编号不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long partyId;

    @Schema(description = "角色", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "角色不能为空")
    @Size(max = 32, message = "角色长度超限")
    private String role;

    @Schema(description = "关联该主体的联系人")
    private Long contactId;

    @Schema(description = "合作关系说明")
    @Size(max = 65535, message = "合作关系说明长度超限")
    private String remark;

}
