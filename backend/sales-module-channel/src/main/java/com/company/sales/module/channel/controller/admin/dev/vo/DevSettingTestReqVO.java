package com.company.sales.module.channel.controller.admin.dev.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 测试 Codeup 连接")
@Data
public class DevSettingTestReqVO {

    @Schema(description = "服务接入点域名")
    private String domain;

    @Schema(description = "组织 ID")
    private String organizationId;

    /** 页面上刚填的令牌；是打码值时用已保存的令牌 */
    @Schema(description = "个人访问令牌")
    private String token;

}
