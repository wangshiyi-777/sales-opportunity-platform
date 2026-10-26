package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 回款台账：合同的应收计划（开票前选择/锁定）")
@Data
public class ReceivableLedgerInvoicePlanRespVO {

    private Long id;

    private Integer installmentNo;

    private String name;

    private BigDecimal amount;

    private LocalDate dueDate;

    private String status;

}
