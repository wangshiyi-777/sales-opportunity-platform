package com.company.sales.module.channel.controller.admin.requirement.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 需求与待确认问题分页 Request VO")
@Data
public class RequirementPageReqVO extends PageParam {

    @Schema(description = "商机编号")
    private Long opportunityId;

    @Schema(description = "类型")
    private String kind;

    @Schema(description = "需求或问题标题")
    private String title;

    @Schema(description = "状态")
    private String status;

    @Schema(description = "确认负责人")
    private Long ownerUserId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
