package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 手机端记客户现场反馈的请求体（R7-16：正文改走请求体，避免写进访问日志）。
 */
@Schema(description = "管理后台 - 手机端现场反馈 Request VO")
@Data
public class ChannelMobileOnsiteFeedbackReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long opportunityId;

    @Schema(description = "客户现场说了什么", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "现场提出报表要加合计列")
    private String text;

    @Schema(description = "项目编号（可空）", example = "2048")
    private Long projectId;
}
