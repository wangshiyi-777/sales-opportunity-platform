package com.company.sales.module.channel.controller.admin.contractparty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 合同参与主体新增/修改 Request VO")
@Data
public class ContractPartySaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "合同参与主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同参与主体编号不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long partyId;

    @Schema(description = "角色", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "角色不能为空")
    @Size(max = 16, message = "角色长度超限")
    private String role;

    @Schema(description = "签署主体名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "签署主体名称快照不能为空")
    @Size(max = 200, message = "签署主体名称快照长度超限")
    private String nameSnapshot;

    @Schema(description = "经办联系人")
    private Long contactId;

}
