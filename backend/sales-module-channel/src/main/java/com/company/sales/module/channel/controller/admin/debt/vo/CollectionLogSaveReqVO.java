package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 催款日志 新增 Request VO")
@Data
public class CollectionLogSaveReqVO {

    @Schema(description = "渠道主体，可空")
    private Long channelPartyId;

    @Schema(description = "商机编号，可空")
    private Long opportunityId;

    @Schema(description = "对接联系人")
    private Long contactId;

    @Schema(description = "催款日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "催款日期不能为空")
    private LocalDate logDate;

    @Schema(description = "方式：call、wechat、visit、letter、email、other", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "催款方式不能为空")
    private String way;

    @Schema(description = "结果：promised、paid、rejected、no_answer、pushed、other", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "催款结果不能为空")
    private String result;

    @Schema(description = "下一步动作")
    private String nextAction;

    @Schema(description = "下次跟进日期")
    private LocalDate nextDate;

    @Schema(description = "沟通内容")
    private String content;

    @Schema(description = "凭证附件编号 JSON 数组")
    private String fileIds;

    @Schema(description = "幂等键")
    private String requestKey;
}
