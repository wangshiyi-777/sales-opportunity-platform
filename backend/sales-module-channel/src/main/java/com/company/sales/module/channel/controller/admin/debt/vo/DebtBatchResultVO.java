package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 批量操作中单项的结果")
@Data
public class DebtBatchResultVO {
    private Long opportunityId;
    private Boolean success;
    @Schema(description = "失败原因")
    private String error;
}
