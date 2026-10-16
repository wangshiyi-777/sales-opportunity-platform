package com.company.sales.module.channel.controller.admin.sharelink.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 商机分享链接")
@Data
public class ShareLinkRespVO {

    private Long id;

    private Long opportunityId;

    private String opportunityName;

    private String token;

    @Schema(description = "分享地址（相对路径）")
    private String url;

    private LocalDateTime expiresTime;

    private String watermark;

    private Integer viewCount;

    private LocalDateTime lastViewTime;

    @Schema(description = "active 有效、revoked 已撤销")
    private String status;

    private String creator;

    private LocalDateTime createTime;
}
