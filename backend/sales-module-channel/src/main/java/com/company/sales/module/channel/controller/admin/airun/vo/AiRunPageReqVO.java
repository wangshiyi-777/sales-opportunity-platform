package com.company.sales.module.channel.controller.admin.airun.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI业务运行与人工采纳分页 Request VO")
@Data
public class AiRunPageReqVO extends PageParam {

    @Schema(description = "授权业务上下文商机编号")
    private Long opportunityId;

    @Schema(description = "运行状态")
    private String status;

    @Schema(description = "助手编码（按助手筛）")
    private String agentCode;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
