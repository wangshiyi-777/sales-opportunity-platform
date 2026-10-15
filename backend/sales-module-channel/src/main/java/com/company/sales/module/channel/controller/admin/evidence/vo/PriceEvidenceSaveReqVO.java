package com.company.sales.module.channel.controller.admin.evidence.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 登记价格凭证")
@Data
public class PriceEvidenceSaveReqVO {

    @NotNull(message = "商机不能为空")
    private Long opportunityId;

    @Schema(description = "cost 成本价、agreed 约定价、contract 合同价", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择价格类型")
    private String priceType;

    @Schema(description = "凭证中的价格（元）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "价格不能为空")
    private BigDecimal amount;

    @Schema(description = "document 文件、email 邮件、chat 聊天、minutes 会议纪要、verbal 口头", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择凭证类型")
    private String evidenceType;

    @Schema(description = "约定发生日期，默认今天")
    private LocalDate occurredDate;

    @Schema(description = "对方经办人")
    @Size(max = 100)
    private String counterpart;

    @Schema(description = "粘贴的聊天或邮件原文")
    @Size(max = 20000)
    private String content;

    @Schema(description = "截图、附件（infra_file 编号 JSON 数组）")
    private String fileIds;

    @Size(max = 500)
    private String remark;

    @Schema(description = "保存后同时把商机上的该价格改成凭证里的价格（成本价、约定价）")
    private Boolean updatePrice;

    @Size(max = 100)
    private String requestKey;
}
