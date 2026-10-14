package com.company.sales.module.channel.controller.admin.invoice.vo;

import com.company.sales.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 开票记录分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class InvoicePageReqVO extends PageParam {

    @Schema(description = "商机编号")
    private Long opportunityId;

    @Schema(description = "本方合同编号")
    private Long contractId;

    @Schema(description = "应收计划编号")
    private Long receivablePlanId;

    @Schema(description = "状态")
    private String status;

    @Schema(description = "发票号码")
    private String invoiceNo;

    @Schema(description = "开票日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] issuedDate;
}
