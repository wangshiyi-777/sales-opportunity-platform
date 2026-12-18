package com.company.sales.module.channel.controller.admin.dev.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 研发设置保存请求（R6-15：不再直接绑定数据库实体，只暴露可编辑字段并做长度/范围约束）。
 */
@Schema(description = "管理后台 - 研发设置保存 Request VO")
@Data
public class DevSettingSaveReqVO {

    @Schema(description = "Codeup 服务接入点域名")
    @Size(max = 128, message = "域名过长")
    private String domain;

    @Schema(description = "云效组织 ID")
    @Size(max = 64, message = "组织 ID 过长")
    private String organizationId;

    @Schema(description = "个人访问令牌（提交打码值视为不修改，清空表示删除）")
    @Size(max = 1024, message = "令牌过长")
    private String token;

    @Schema(description = "是否开启 AI Review")
    private Boolean reviewEnabled;

    @Schema(description = "审查通过后是否自动推送")
    private Boolean reviewPushEnabled;

    @Schema(description = "每日 token 额度")
    @Min(value = 0, message = "额度不能为负")
    @Max(value = 100_000_000_000L, message = "额度过大")
    private Long dailyTokenBudget;

    @Schema(description = "默认审查要点")
    @Size(max = 8000, message = "审查要点过长")
    private String defaultReviewRules;

    @Schema(description = "本地副本根目录")
    @Size(max = 512, message = "路径过长")
    private String mirrorRoot;

    @Schema(description = "副本总上限（MB）")
    @Min(value = 0, message = "上限不能为负")
    private Long mirrorQuotaMb;

    @Schema(description = "深度分析并发数")
    @Min(value = 1, message = "并发数至少为 1")
    @Max(value = 64, message = "并发数过大")
    private Integer deepConcurrency;

    @Schema(description = "单仓库深度分析 token 上限")
    @Min(value = 0, message = "上限不能为负")
    private Long deepTokenLimit;
}
