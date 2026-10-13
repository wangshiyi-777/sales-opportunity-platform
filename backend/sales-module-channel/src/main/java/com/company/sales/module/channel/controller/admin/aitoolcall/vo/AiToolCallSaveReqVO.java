package com.company.sales.module.channel.controller.admin.aitoolcall.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI受限工具调用及确认留痕新增/修改 Request VO")
@Data
public class AiToolCallSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "AI业务运行编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "AI业务运行编号不能为空")
    private Long aiRunId;

    @Schema(description = "运行内调用序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "运行内调用序号不能为空")
    private Integer sequenceNo;

    @Schema(description = "白名单工具编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "白名单工具编码不能为空")
    @Size(max = 100, message = "白名单工具编码长度超限")
    private String toolCode;

    @Schema(description = "类型：read读取、write写入", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "类型：read读取、write写入不能为空")
    @Size(max = 16, message = "类型：read读取、write写入长度超限")
    private String operation;

    @Schema(description = "脱敏输入参数及资源引用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "脱敏输入参数及资源引用不能为空")
    private String inputSnapshot;

    @Schema(description = "写操作预览内容及版本")
    private String previewSnapshot;

    @Schema(description = "脱敏执行结果或引用")
    private String outputSnapshot;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "状态不能为空")
    @Size(max = 24, message = "状态长度超限")
    private String status;

    @Schema(description = "写操作确认用户")
    private Long confirmedBy;

    @Schema(description = "确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "执行开始时间")
    private LocalDateTime startedTime;

    @Schema(description = "执行结束时间")
    private LocalDateTime endedTime;

    @Schema(description = "调用幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "调用幂等键不能为空")
    @Size(max = 100, message = "调用幂等键长度超限")
    private String requestKey;

    @Schema(description = "错误摘要，不含密钥")
    @Size(max = 65535, message = "错误摘要，不含密钥长度超限")
    private String errorSummary;

}
