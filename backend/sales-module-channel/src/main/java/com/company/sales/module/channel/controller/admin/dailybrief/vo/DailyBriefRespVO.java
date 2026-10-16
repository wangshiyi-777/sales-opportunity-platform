package com.company.sales.module.channel.controller.admin.dailybrief.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 每日一句话简报 Response VO")
@Data
public class DailyBriefRespVO {

    private Long id;
    private LocalDate briefDate;
    private String content;
    private LocalDateTime createTime;
}
