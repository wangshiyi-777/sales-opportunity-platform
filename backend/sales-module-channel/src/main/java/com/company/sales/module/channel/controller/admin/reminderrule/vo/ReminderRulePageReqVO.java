package com.company.sales.module.channel.controller.admin.reminderrule.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 租户业务提醒规则分页 Request VO")
@Data
public class ReminderRulePageReqVO extends PageParam {

    @Schema(description = "规则编码")
    private String code;

    @Schema(description = "规则名称")
    private String name;

    @Schema(description = "类型")
    private String kind;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
