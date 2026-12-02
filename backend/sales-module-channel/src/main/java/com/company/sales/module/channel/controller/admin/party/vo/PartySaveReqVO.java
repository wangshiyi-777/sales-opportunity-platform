package com.company.sales.module.channel.controller.admin.party.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 参与主体（个人或组织）新增/修改 Request VO")
@Data
public class PartySaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "主体编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "主体编码不能为空")
    @Size(max = 64, message = "主体编码长度超限")
    private String code;

    @Schema(description = "主体名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "主体名称不能为空")
    @Size(max = 200, message = "主体名称长度超限")
    private String name;

    @Schema(description = "主体形态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "主体形态不能为空")
    @Size(max = 16, message = "主体形态长度超限")
    private String kind;

    @Schema(description = "统一社会信用代码或登记号")
    @Size(max = 64, message = "统一社会信用代码或登记号长度超限")
    private String registrationNo;

    @Schema(description = "上级渠道主体编号，用于欠款按上级汇总")
    private Long parentId;

    @Schema(description = "维护负责人，关联system_users", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "维护负责人，关联system_users不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "状态：0正常、1停用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "状态：0正常、1停用不能为空")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 65535, message = "备注长度超限")
    private String remark;

    private String taxNo;
    private String bankName;
    private String bankAccount;
    private String billingAddressPhone;
}
