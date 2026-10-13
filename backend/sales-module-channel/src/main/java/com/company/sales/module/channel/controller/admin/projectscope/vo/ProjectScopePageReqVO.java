package com.company.sales.module.channel.controller.admin.projectscope.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 已确认交付范围快照分页 Request VO")
@Data
public class ProjectScopePageReqVO extends PageParam {

    @Schema(description = "交付项目编号")
    private Long projectId;

    @Schema(description = "确认功能名称快照")
    private String name;

    @Schema(description = "状态：active有效、removed经确认移除")
    private String status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
