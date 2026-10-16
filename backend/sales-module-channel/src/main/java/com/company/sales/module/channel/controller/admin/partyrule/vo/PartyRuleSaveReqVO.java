package com.company.sales.module.channel.controller.admin.partyrule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 合作底线规则 新增/修改 Request VO")
@Data
public class PartyRuleSaveReqVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "渠道主体，为空即全局规则")
    private Long channelPartyId;

    @Schema(description = "规则类型：agreed_cost_floor 约定价/成本价下限、contract_agreed_floor 合同价/约定价下限、party_debt_cap 单渠道欠款上限、project_gap_cap 单项目差额上限",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "规则类型不能为空")
    private String ruleType;

    @Schema(description = "阈值：比率为小数（如 0.8），金额为元", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "阈值不能为空")
    private BigDecimal threshold;

    @Schema(description = "是否启用")
    private Boolean enabled;

    @Schema(description = "说明")
    private String remark;
}
