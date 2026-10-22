package com.company.sales.module.channel.controller.admin.opportunity.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 渠道商机分页 Request VO")
@Data
public class OpportunityPageReqVO extends PageParam {

    @Schema(description = "商机编码")
    private String code;

    @Schema(description = "商机名称")
    private String name;

    @Schema(description = "商机负责人")
    private Long ownerUserId;

    @Schema(description = "阶段")
    private String stage;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

    @Schema(description = "关注：owed 有欠款、stuck 卡住 30 天以上、risk 高风险、clue 有待确认线索")
    private String focus;

}
