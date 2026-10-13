package com.company.sales.module.channel.controller.admin.partycontact.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 主体联系人 Response VO")
@Data
@ExcelIgnoreUnannotated
public class PartyContactRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "所属主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("所属主体编号")
    private Long partyId;

    @Schema(description = "联系人姓名", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("联系人姓名")
    private String name;

    @Schema(description = "职务")
    @ExcelProperty("职务")
    private String position;

    @Schema(description = "电话")
    @ExcelProperty("电话")
    private String phone;

    @Schema(description = "邮箱")
    @ExcelProperty("邮箱")
    private String email;

    @Schema(description = "是否主要联系人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "是否主要联系人", converter = DictConvert.class)
    @DictFormat("channel_boolean")
    private Boolean isPrimary;

    @Schema(description = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
