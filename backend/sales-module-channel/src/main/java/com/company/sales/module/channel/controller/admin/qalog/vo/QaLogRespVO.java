package com.company.sales.module.channel.controller.admin.qalog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问答留痕")
@Data
public class QaLogRespVO {

    private Long id;

    private String question;

    private String answer;

    @Schema(description = "回答时的关键数字（JSON）")
    private String snapshot;

    private String asker;

    private LocalDateTime askedTime;
}
