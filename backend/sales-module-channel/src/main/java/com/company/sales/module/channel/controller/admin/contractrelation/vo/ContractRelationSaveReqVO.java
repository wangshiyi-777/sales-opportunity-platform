package com.company.sales.module.channel.controller.admin.contractrelation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 上游合同与本方合同对应关系新增/修改 Request VO")
@Data
public class ContractRelationSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "上游合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "上游合同编号不能为空")
    private Long upstreamContractId;

    @Schema(description = "本方合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "本方合同编号不能为空")
    private Long ownContractId;

    @Schema(description = "对应关系说明")
    @Size(max = 65535, message = "对应关系说明长度超限")
    private String remark;

}
