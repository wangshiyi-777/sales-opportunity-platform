package com.company.sales.module.system.controller.admin.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 刷新令牌请求体（H5-6：刷新令牌改走请求体，避免出现在 URL 与访问日志）。
 */
@Schema(description = "管理后台 - 刷新令牌 Request VO")
@Data
public class AuthRefreshTokenReqVO {

    @Schema(description = "刷新令牌", requiredMode = Schema.RequiredMode.REQUIRED, example = "xxxxxx")
    private String refreshToken;
}
