package com.company.sales.module.channel.controller.admin.importexcel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - Excel 项目进展导入结果（预览或执行）")
@Data
public class ExcelImportResultVO {

    @Schema(description = "是否为预览（预览不写数据）")
    private Boolean preview;

    private Integer total = 0;
    private Integer created = 0;
    private Integer updated = 0;
    private Integer unchanged = 0;
    private Integer skipped = 0;
    private Integer failed = 0;

    @Schema(description = "跳过的工作表及原因")
    private List<String> skippedSheets = new ArrayList<>();

    private List<Row> rows = new ArrayList<>();

    @Schema(description = "单行结果")
    @Data
    public static class Row {
        private String sheet;
        private Integer rowNo;
        private String name;
        @Schema(description = "create 新建 / update 更新 / unchanged 无变化 / skip 跳过 / fail 失败")
        private String action;
        private Long opportunityId;
        private List<String> changes = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();
        private String error;
    }
}
