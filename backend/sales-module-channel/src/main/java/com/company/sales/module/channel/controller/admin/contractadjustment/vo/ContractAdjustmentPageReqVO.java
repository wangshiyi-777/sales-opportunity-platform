package com.company.sales.module.channel.controller.admin.contractadjustment.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 合同金额调整确认记录分页 Request VO")
@Data
public class ContractAdjustmentPageReqVO extends PageParam {

    @Schema(description = "合同编号")
    private Long contractId;

    @Schema(description = "调整单编码")
    private String code;

    @Schema(description = "状态：draft、confirmed、void")
    private String status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
