package com.company.sales.module.channel.controller.admin.change.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 项目需求变更单分页 Request VO")
@Data
public class ChangePageReqVO extends PageParam {

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "变更单编码")
    private String code;

    @Schema(description = "变更标题")
    private String title;

    @Schema(description = "评估负责人")
    private Long ownerUserId;

    @Schema(description = "状态")
    private String status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
