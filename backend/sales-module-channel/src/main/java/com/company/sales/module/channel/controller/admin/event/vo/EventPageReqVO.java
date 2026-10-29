package com.company.sales.module.channel.controller.admin.event.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 业务时间线与关键状态事件分页 Request VO")
@Data
public class EventPageReqVO extends PageParam {

    @Schema(description = "商机编号，用于统一时间线")
    private Long opportunityId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

    @Schema(description = "事件对象类型（可多选，如 receipt / receipt_allocation）")
    private List<String> targetTypes;

    @Schema(description = "动作（可多选，如 delete / void / reverse）")
    private List<String> actions;

    @Schema(description = "操作人编号（0 表示系统自动）")
    private Long actorUserId;

}
