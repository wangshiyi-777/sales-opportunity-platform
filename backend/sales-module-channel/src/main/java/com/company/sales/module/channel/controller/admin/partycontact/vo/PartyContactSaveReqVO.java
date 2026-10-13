package com.company.sales.module.channel.controller.admin.partycontact.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;

@Schema(description = "管理后台 - 主体联系人新增/修改 Request VO")
@Data
public class PartyContactSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "所属主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "所属主体编号不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long partyId;

    @Schema(description = "联系人姓名", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "联系人姓名不能为空")
    @Size(max = 100, message = "联系人姓名长度超限")
    private String name;

    @Schema(description = "职务")
    @Size(max = 100, message = "职务长度超限")
    private String position;

    @Schema(description = "电话")
    @Size(max = 32, message = "电话长度超限")
    private String phone;

    @Schema(description = "邮箱")
    @Size(max = 200, message = "邮箱长度超限")
    @Email(message = "邮箱格式不正确")
    private String email;

    @Schema(description = "是否主要联系人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "是否主要联系人不能为空")
    private Boolean isPrimary;

    @Schema(description = "备注")
    @Size(max = 65535, message = "备注长度超限")
    private String remark;

}
