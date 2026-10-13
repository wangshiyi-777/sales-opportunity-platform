package com.company.sales.module.channel.controller.admin.opportunitymember.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 商机协作成员授权 Response VO")
@Data
@ExcelIgnoreUnannotated
public class OpportunityMemberRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "协作用户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("协作用户编号")
    private Long userId;

    @Schema(description = "访问级别：read只读、write编辑", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "访问级别：read只读、write编辑", converter = DictConvert.class)
    @DictFormat("channel_opportunity_member_access_level")
    private String accessLevel;

    @Schema(description = "授权人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("授权人")
    private Long grantedBy;

    @Schema(description = "授权时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("授权时间")
    private LocalDateTime grantedTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
