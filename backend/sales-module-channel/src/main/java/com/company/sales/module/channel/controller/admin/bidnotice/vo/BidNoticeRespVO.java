package com.company.sales.module.channel.controller.admin.bidnotice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 中标公告 Response VO")
@Data
public class BidNoticeRespVO {

    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private String title;
    private String url;
    private String source;
    private LocalDate foundDate;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
}
