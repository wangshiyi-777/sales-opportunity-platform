package com.company.sales.module.channel.controller.admin.qalog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 记录问答")
@Data
public class QaLogSaveReqVO {

    @Schema(description = "问题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "问题不能为空")
    @Size(max = 1000)
    private String question;

    @Schema(description = "回答")
    @Size(max = 20000)
    private String answer;

    @Schema(description = "回答时的关键数字（JSON 字符串）")
    private String snapshot;

    @Schema(description = "提问人")
    @Size(max = 64)
    private String asker;

    @Schema(description = "提问时间，默认当前时间")
    private LocalDateTime askedTime;
}
