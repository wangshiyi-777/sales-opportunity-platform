package com.company.sales.module.channel.controller.admin.importexcel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 采纳备注线索")
@Data
public class ImportClueAdoptReqVO {

    @Schema(description = "线索编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "线索编号不能为空")
    private Long id;

    @Schema(description = "金额，不填用预填值")
    private BigDecimal amount;

    @Schema(description = "日期，不填用预填值")
    private LocalDate targetDate;

    @Schema(description = "费率（扣点为点数，如 6），不填用预填值")
    private BigDecimal rate;

}
