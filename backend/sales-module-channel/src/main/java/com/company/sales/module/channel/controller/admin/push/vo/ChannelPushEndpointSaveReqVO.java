package com.company.sales.module.channel.controller.admin.push.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保存推送端点入参。
 *
 * <p>webhookUrl / signSecret 回传打码值（含 {@code ...}）时视为不修改。
 */
@Schema(description = "管理后台 - 保存推送端点")
@Data
public class ChannelPushEndpointSaveReqVO {

    @Schema(description = "推送平台：wecom（企微）/ feishu（飞书）/ dingtalk（钉钉）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请选择推送平台")
    @Size(max = 16, message = "推送平台长度超限")
    private String platform;

    @Schema(description = "Webhook 地址；回传打码值表示不修改")
    @Size(max = 1024, message = "Webhook 地址过长")
    private String webhookUrl;

    @Schema(description = "签名密钥（可空）；回传打码值表示不修改")
    @Size(max = 512, message = "签名密钥过长")
    private String signSecret;

    @Schema(description = "是否启用")
    private Boolean enabled;

    @Schema(description = "并发版本，修改时必填")
    private Integer lockVersion;
}
