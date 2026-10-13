package com.company.sales.module.channel.controller.admin.contractparty.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 合同参与主体分页 Request VO")
@Data
public class ContractPartyPageReqVO extends PageParam {

    @Schema(description = "合同编号")
    private Long contractId;

    @Schema(description = "合同参与主体编号")
    private Long partyId;

    @Schema(description = "角色")
    private String role;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
