package com.company.sales.module.channel.controller.admin.nlquery.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 一句话问数据 Request VO")
@Data
public class NlQueryAskReqVO {

    @Schema(description = "问题，例如「现在欠款多少」", requiredMode = Schema.RequiredMode.REQUIRED, example = "现在欠款多少")
    @NotBlank(message = "问题不能为空")
    @Size(max = 500, message = "问题过长")
    private String question;
}
