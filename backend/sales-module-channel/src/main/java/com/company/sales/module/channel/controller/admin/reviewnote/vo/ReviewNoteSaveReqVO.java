package com.company.sales.module.channel.controller.admin.reviewnote.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 复盘笔记保存 Request VO")
@Data
public class ReviewNoteSaveReqVO {

    @Schema(description = "周期类型：week 周 / month 月 / year 年", requiredMode = Schema.RequiredMode.REQUIRED, example = "month")
    @NotBlank(message = "周期类型不能为空")
    private String periodType;

    @Schema(description = "周期键：2026-W45 / 2026-11 / 2026", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @NotBlank(message = "周期不能为空")
    private String periodKey;

    @Schema(description = "做得好的")
    @Size(max = 2000, message = "做得好的最多 2000 字")
    private String good;

    @Schema(description = "问题")
    @Size(max = 2000, message = "问题最多 2000 字")
    private String bad;

    @Schema(description = "下个月要做的")
    @Size(max = 2000, message = "下个月要做的最多 2000 字")
    private String next;

}
