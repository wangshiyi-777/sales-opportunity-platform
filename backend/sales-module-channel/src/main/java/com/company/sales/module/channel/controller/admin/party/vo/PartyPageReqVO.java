package com.company.sales.module.channel.controller.admin.party.vo;

import lombok.*;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
import com.company.sales.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static com.company.sales.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 参与主体（个人或组织）分页 Request VO")
@Data
public class PartyPageReqVO extends PageParam {

    @Schema(description = "主体编码")
    private String code;

    @Schema(description = "主体名称")
    private String name;

    @Schema(description = "主体形态")
    private String kind;

    @Schema(description = "维护负责人，关联system_users")
    private Long ownerUserId;

    @Schema(description = "状态：0正常、1停用")
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
