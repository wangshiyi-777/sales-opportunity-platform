package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 欠款账龄 Response VO")
@Data
public class DebtAgingRespVO {

    @Schema(description = "账龄分组：y2026q3 之类；unknown 表示缺欠款产生日")
    private String bucket;
    private String label;
    private Integer projectCount;
    private BigDecimal amount;

    @Schema(description = "分组明细")
    private List<DebtProjectRespVO> projects;
}
