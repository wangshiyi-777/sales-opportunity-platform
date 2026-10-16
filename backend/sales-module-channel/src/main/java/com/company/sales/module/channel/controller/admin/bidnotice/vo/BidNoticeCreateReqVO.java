package com.company.sales.module.channel.controller.admin.bidnotice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 中标公告 创建 Request VO")
@Data
public class BidNoticeCreateReqVO {

    @Schema(description = "关联商机编号，可空")
    private Long opportunityId;

    @Schema(description = "公告标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "公告标题不能为空")
    private String title;

    @Schema(description = "公告链接")
    private String url;

    @Schema(description = "来源")
    private String source;

    @Schema(description = "发现日期，默认今天")
    private LocalDate foundDate;

    @Schema(description = "备注")
    private String remark;
}
