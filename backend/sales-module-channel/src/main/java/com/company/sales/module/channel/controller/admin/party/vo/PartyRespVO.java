package com.company.sales.module.channel.controller.admin.party.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 参与主体（个人或组织） Response VO")
@Data
@ExcelIgnoreUnannotated
public class PartyRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "主体编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("主体编码")
    private String code;

    @Schema(description = "主体名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("主体名称")
    private String name;

    @Schema(description = "主体形态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "主体形态", converter = DictConvert.class)
    @DictFormat("channel_party_kind")
    private String kind;

    @Schema(description = "统一社会信用代码或登记号")
    @ExcelProperty("统一社会信用代码或登记号")
    private String registrationNo;

    @Schema(description = "上级渠道主体编号")
    private Long parentId;

    @Schema(description = "维护负责人，关联system_users", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("维护负责人，关联system_users")
    private Long ownerUserId;

    @Schema(description = "状态：0正常、1停用", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态：0正常、1停用", converter = DictConvert.class)
    @DictFormat("channel_party_status")
    private Integer status;

    @Schema(description = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    private String taxNo;
    private String bankName;
    private String bankAccount;
    private String billingAddressPhone;
}
