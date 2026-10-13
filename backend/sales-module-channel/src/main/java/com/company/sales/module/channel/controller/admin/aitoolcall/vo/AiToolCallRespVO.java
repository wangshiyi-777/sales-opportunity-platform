package com.company.sales.module.channel.controller.admin.aitoolcall.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - AI受限工具调用及确认留痕 Response VO")
@Data
@ExcelIgnoreUnannotated
public class AiToolCallRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "AI业务运行编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("AI业务运行编号")
    private Long aiRunId;

    @Schema(description = "运行内调用序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("运行内调用序号")
    private Integer sequenceNo;

    @Schema(description = "白名单工具编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("白名单工具编码")
    private String toolCode;

    @Schema(description = "类型：read读取、write写入", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "类型：read读取、write写入", converter = DictConvert.class)
    @DictFormat("channel_ai_tool_call_operation")
    private String operation;

    @Schema(description = "脱敏输入参数及资源引用", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("脱敏输入参数及资源引用")
    private String inputSnapshot;

    @Schema(description = "写操作预览内容及版本")
    @ExcelProperty("写操作预览内容及版本")
    private String previewSnapshot;

    @Schema(description = "脱敏执行结果或引用")
    @ExcelProperty("脱敏执行结果或引用")
    private String outputSnapshot;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_ai_tool_call_status")
    private String status;

    @Schema(description = "写操作确认用户")
    @ExcelProperty("写操作确认用户")
    private Long confirmedBy;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "执行开始时间")
    @ExcelProperty("执行开始时间")
    private LocalDateTime startedTime;

    @Schema(description = "执行结束时间")
    @ExcelProperty("执行结束时间")
    private LocalDateTime endedTime;

    @Schema(description = "调用幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("调用幂等键")
    private String requestKey;

    @Schema(description = "错误摘要，不含密钥")
    @ExcelProperty("错误摘要，不含密钥")
    private String errorSummary;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
