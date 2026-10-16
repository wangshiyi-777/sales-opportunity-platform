package com.company.sales.module.channel.controller.admin.sharelink.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 分享链接查看结果")
@Data
public class ShareLinkViewRespVO {

    private Long opportunityId;

    private String opportunityName;

    private String opportunityCode;

    private String stage;

    private BigDecimal agreedPrice;

    @Schema(description = "水印文字")
    private String watermark;

    private Integer viewCount;

    private LocalDateTime expiresTime;
}
