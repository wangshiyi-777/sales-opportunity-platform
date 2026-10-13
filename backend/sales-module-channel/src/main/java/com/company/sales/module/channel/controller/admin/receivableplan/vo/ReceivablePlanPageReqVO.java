package com.company.sales.module.channel.controller.admin.receivableplan.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 本方合同应收计划分页 Request VO")
@Data
public class ReceivablePlanPageReqVO extends PageParam {

    @Schema(description = "本方合同编号，上游合同不得生成本方应收")
    private Long contractId;

    @Schema(description = "应收款项名称")
    private String name;

    @Schema(description = "计划状态")
    private String status;

    @Schema(description = "催收负责人")
    private Long ownerUserId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
