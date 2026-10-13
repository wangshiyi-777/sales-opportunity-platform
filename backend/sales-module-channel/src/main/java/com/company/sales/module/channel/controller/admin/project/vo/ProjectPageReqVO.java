package com.company.sales.module.channel.controller.admin.project.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 交付项目分页 Request VO")
@Data
public class ProjectPageReqVO extends PageParam {

    @Schema(description = "来源商机编号")
    private Long opportunityId;

    @Schema(description = "项目编码")
    private String code;

    @Schema(description = "项目名称")
    private String name;

    @Schema(description = "交付负责人")
    private Long ownerUserId;

    @Schema(description = "状态")
    private String status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
