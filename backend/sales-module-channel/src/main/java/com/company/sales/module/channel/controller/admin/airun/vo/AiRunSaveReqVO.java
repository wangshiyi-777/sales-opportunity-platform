package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI业务运行与人工采纳新增/修改 Request VO")
@Data
public class AiRunSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "授权业务上下文商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "授权业务上下文商机编号不能为空")
    private Long opportunityId;

    @Schema(description = "发起用户，工具复用其身份", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发起用户，工具复用其身份不能为空")
    private Long actorUserId;

    @Schema(description = "助手编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "助手编码不能为空")
    @Size(max = 64, message = "助手编码长度超限")
    private String agentCode;

    @Schema(description = "渠道商机管理平台 AI模型编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "渠道商机管理平台 AI模型编号不能为空")
    private Long modelId;

    @Schema(description = "提示词版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "提示词版本不能为空")
    @Size(max = 64, message = "提示词版本长度超限")
    private String promptVersion;

    @Schema(description = "输入资源引用及版本，按权限裁剪", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "输入资源引用及版本，按权限裁剪不能为空")
    private String inputReferences;

    @Schema(description = "AI草稿或风险建议")
    private String outputContent;

    @Schema(description = "输出资源引用")
    private String outputReferences;

    @Schema(description = "运行状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "运行状态不能为空")
    @Size(max = 16, message = "运行状态长度超限")
    private String status;

    @Schema(description = "采纳状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "采纳状态不能为空")
    @Size(max = 16, message = "采纳状态长度超限")
    private String adoptionStatus;

    @Schema(description = "人工采纳用户")
    private Long adoptedBy;

    @Schema(description = "人工采纳时间")
    private LocalDateTime adoptedTime;

    @Schema(description = "采纳后的资源、修改内容与版本引用")
    private String adoptionResult;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startedTime;

    @Schema(description = "结束时间")
    private LocalDateTime endedTime;

    @Schema(description = "错误摘要，不含密钥")
    @Size(max = 65535, message = "错误摘要，不含密钥长度超限")
    private String errorSummary;

}
