package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 到账未核销（还有余额没核销到应收计划）")
@Data
public class ReceivableLedgerUnallocatedRespVO {

    private Long receiptId;
    private Long opportunityId;
    private String opportunityName;
    @Schema(description = "到账金额")
    private BigDecimal amount;
    @Schema(description = "未核销余额")
    private BigDecimal unallocated;
    @Schema(description = "到账时间：LocalDateTime 序列化为 epoch 毫秒（F-24），前端统一走 formatDateTime 显示，不直接展示数字")
    private LocalDateTime receivedTime;
    @Schema(description = "这个项目还有几期没收清（可核销目标）；0 表示还没排应收计划")
    private Integer openPlanCount;

}
