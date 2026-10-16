package com.company.sales.module.channel.controller.admin.handover.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 交接包未兑现承诺")
@Data
@ExcelIgnoreUnannotated
public class HandoverPromiseVO {

    @Schema(description = "承诺人")
    @ExcelProperty("承诺人")
    private String contactName;

    @Schema(description = "承诺金额")
    @ExcelProperty("承诺金额")
    private BigDecimal amount;

    @Schema(description = "已兑现")
    @ExcelProperty("已兑现")
    private BigDecimal fulfilledAmount;

    @Schema(description = "未兑现")
    @ExcelProperty("未兑现")
    private BigDecimal outstandingAmount;

    @Schema(description = "承诺日期")
    @ExcelProperty("承诺日期")
    private LocalDate promisedDate;

    @Schema(description = "状态：open 待兑现、partial 部分兑现")
    @ExcelProperty("状态")
    private String status;
}
