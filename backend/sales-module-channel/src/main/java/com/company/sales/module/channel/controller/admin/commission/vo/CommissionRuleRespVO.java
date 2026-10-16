package com.company.sales.module.channel.controller.admin.commission.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 提成规则 Response VO")
@Data
public class CommissionRuleRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "用户编号，为空即默认规则")
    private Long userId;
    @Schema(description = "用户昵称")
    private String userName;
    @Schema(description = "提成比例，如 0.03 表示 3%")
    private BigDecimal rate;
    @Schema(description = "提成基数：receipt 回款额、contract 合同额")
    private String base;
    @Schema(description = "说明")
    private String remark;
}
