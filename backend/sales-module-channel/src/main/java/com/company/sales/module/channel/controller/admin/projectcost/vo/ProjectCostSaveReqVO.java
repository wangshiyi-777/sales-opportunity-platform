package com.company.sales.module.channel.controller.admin.projectcost.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 项目实际成本 新增 Request VO")
@Data
public class ProjectCostSaveReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "成本类型：labor 人工、outsource 外包、purchase 采购、travel 差旅、other 其他", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "成本类型不能为空")
    private String costType;

    @Schema(description = "金额；人工成本可留空，由人天 × 单价算出")
    private BigDecimal amount;

    @Schema(description = "人天（人工成本）")
    private BigDecimal manDays;

    @Schema(description = "人天单价")
    private BigDecimal unitPrice;

    @Schema(description = "发生日期，默认今天")
    private LocalDate occurredDate;

    @Schema(description = "收款方")
    private String payee;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "附件编号 JSON 数组")
    private String fileIds;

    @Schema(description = "幂等键")
    private String requestKey;
}
