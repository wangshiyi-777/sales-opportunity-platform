package com.company.sales.module.channel.controller.admin.airun.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - AI业务运行与人工采纳 Response VO")
@Data
@ExcelIgnoreUnannotated
public class AiRunRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "授权业务上下文商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("授权业务上下文商机编号")
    private Long opportunityId;

    @Schema(description = "发起用户，工具复用其身份", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("发起用户，工具复用其身份")
    private Long actorUserId;

    @Schema(description = "助手编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("助手编码")
    private String agentCode;

    @Schema(description = "渠道商机管理平台 AI模型编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("渠道商机管理平台 AI模型编号")
    private Long modelId;

    @Schema(description = "提示词版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("提示词版本")
    private String promptVersion;

    @Schema(description = "输入资源引用及版本，按权限裁剪", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("输入资源引用及版本，按权限裁剪")
    private String inputReferences;

    @Schema(description = "AI草稿或风险建议")
    @ExcelProperty("AI草稿或风险建议")
    private String outputContent;

    @Schema(description = "输出资源引用")
    @ExcelProperty("输出资源引用")
    private String outputReferences;

    @Schema(description = "运行状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "运行状态", converter = DictConvert.class)
    @DictFormat("channel_ai_run_status")
    private String status;

    @Schema(description = "采纳状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "采纳状态", converter = DictConvert.class)
    @DictFormat("channel_ai_run_adoption_status")
    private String adoptionStatus;

    @Schema(description = "人工采纳用户")
    @ExcelProperty("人工采纳用户")
    private Long adoptedBy;

    @Schema(description = "人工采纳时间")
    @ExcelProperty("人工采纳时间")
    private LocalDateTime adoptedTime;

    @Schema(description = "采纳后的资源、修改内容与版本引用")
    @ExcelProperty("采纳后的资源、修改内容与版本引用")
    private String adoptionResult;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("开始时间")
    private LocalDateTime startedTime;

    @Schema(description = "结束时间")
    @ExcelProperty("结束时间")
    private LocalDateTime endedTime;

    @Schema(description = "错误摘要，不含密钥")
    @ExcelProperty("错误摘要，不含密钥")
    private String errorSummary;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    @Schema(description = "输入 token")
    private Integer inputTokens;

    @Schema(description = "输出 token")
    private Integer outputTokens;

    @Schema(description = "耗时毫秒")
    private Long durationMs;

}
