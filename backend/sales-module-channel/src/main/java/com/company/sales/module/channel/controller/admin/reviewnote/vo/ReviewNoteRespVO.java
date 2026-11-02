package com.company.sales.module.channel.controller.admin.reviewnote.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 复盘笔记 Response VO")
@Data
public class ReviewNoteRespVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "周期类型：week / month / year")
    private String periodType;

    @Schema(description = "周期键")
    private String periodKey;

    @Schema(description = "做得好的")
    private String good;

    @Schema(description = "问题")
    private String bad;

    @Schema(description = "下个月要做的")
    private String next;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
