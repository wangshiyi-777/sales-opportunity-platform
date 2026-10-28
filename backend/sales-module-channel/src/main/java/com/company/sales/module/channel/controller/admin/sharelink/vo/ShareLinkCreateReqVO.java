package com.company.sales.module.channel.controller.admin.sharelink.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 创建分享链接")
@Data
public class ShareLinkCreateReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机不能为空")
    private Long opportunityId;

    @Schema(description = "过期时间；不填默认 7 天，最长 90 天（不允许永久有效）")
    private LocalDateTime expiresTime;

    @Schema(description = "水印文字，为空时自动生成")
    @Size(max = 200)
    private String watermark;

    @Schema(description = "幂等键，可空")
    @Size(max = 100)
    private String requestKey;
}
