package com.company.sales.module.channel.controller.admin.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 对账单状态：发出、对方确认、有异议、作废")
@Data
public class StatementStatusReqVO {

    @NotNull(message = "对账单不能为空")
    private Long id;

    @Schema(description = "sent 已发出、confirmed 对方确认、disputed 有异议、void 作废")
    @NotEmpty(message = "请选择操作")
    private String status;

    @Schema(description = "对方确认人")
    @Size(max = 100)
    private String confirmBy;

    @Schema(description = "对方确认日期，默认今天")
    private LocalDate confirmedDate;

    @Schema(description = "签字盖章件、确认截图（infra_file 编号 JSON 数组）")
    private String fileIds;

    @Schema(description = "异议说明或作废原因")
    @Size(max = 2000)
    private String note;
}
