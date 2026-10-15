package com.company.sales.module.channel.controller.admin.importexcel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 修正 Excel 备注解析（下次导入同一条按修正处理）")
@Data
public class RemarkFixReqVO {

    @NotEmpty(message = "导入识别键不能为空")
    @Size(max = 300)
    private String importKey;

    @NotEmpty(message = "条目哈希不能为空")
    @Size(max = 32)
    private String textHash;

    @Schema(description = "修正后的类型：receipt、invoice、sign、won、bid、quote、no_progress、other、ignore；为空表示不改类型")
    private String kind;

    @Schema(description = "修正后的日期；为空表示不改日期")
    private LocalDate date;
}
