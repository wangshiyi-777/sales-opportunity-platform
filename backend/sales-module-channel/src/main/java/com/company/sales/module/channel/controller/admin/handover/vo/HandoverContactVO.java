package com.company.sales.module.channel.controller.admin.handover.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 交接包对接人")
@Data
@ExcelIgnoreUnannotated
public class HandoverContactVO {

    @Schema(description = "姓名")
    @ExcelProperty("姓名")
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

    @Schema(description = "主要联系人")
    @ExcelProperty("主要联系人")
    private Boolean primary;

    @Schema(description = "备注")
    @ExcelProperty("备注")
    private String remark;
}
