package com.company.sales.module.channel.controller.admin.opportunityparty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 商机参与方与角色 Response VO")
@Data
@ExcelIgnoreUnannotated
public class OpportunityPartyRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "参与主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("参与主体编号")
    private Long partyId;

    @Schema(description = "角色", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "角色", converter = DictConvert.class)
    @DictFormat("channel_opportunity_party_role")
    private String role;

    @Schema(description = "关联该主体的联系人")
    @ExcelProperty("关联该主体的联系人")
    private Long contactId;

    @Schema(description = "合作关系说明")
    @ExcelProperty("合作关系说明")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
