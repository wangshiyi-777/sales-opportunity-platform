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

    @Schema(description = "备注中识别存疑、需要确认的条目数")
    private Integer doubtfulCount = 0;
    @Schema(description = "备注中识别到的待确认线索数（扣点、年费、付款条款、欠款说法）")
    private Integer clueCount = 0;
    @Schema(description = "开票/到账日期在备注中找不到、记为导入当天的笔数")
    private Integer unknownDateCount = 0;

    @Schema(description = "导入批次编号（真正导入后才有），可在导入记录中查看与撤回")
    private Long batchId;
    @Schema(description = "同一份文件之前导入过的时间，为空表示没导入过")
    private String duplicateOf;
    @Schema(description = "各类变化计数：新项目、阶段推进、新签合同、新开票、新回款、价格变化、结算/回款通道、跟进")
    private java.util.Map<String, Integer> stats;
    @Schema(description = "导入前欠款：outstanding 还欠、owed 欠款合计、byChannel 按渠道")
    private java.util.Map<String, Object> debtBefore;
    @Schema(description = "导入后欠款")
    private java.util.Map<String, Object> debtAfter;

    @Schema(description = "本次导入 Excel 侧的合计（按渠道：合同额 / 已收 / 还欠），迁移对账用")
    private java.util.Map<String, Object> excelTotals;

    @Schema(description = "上次导入有、这次表里没有的项目（只列出，不自动处理）")
    private List<MissingProject> missingProjects = new ArrayList<>();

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
        @Schema(description = "开票/到账日期在备注中找不到、记为导入当天的笔数")
        private Integer unknownDates = 0;
        @Schema(description = "Excel 导入识别键，修正备注解析时回传")
        private String importKey;
        @Schema(description = "校验提示（如疑似同名）")
        private List<Issue> issues = new ArrayList<>();
        @Schema(description = "备注解析出的时间线（不含「暂无进展」）")
        private List<TimelineItem> timeline = new ArrayList<>();
        @Schema(description = "待确认线索")
        private List<ClueItem> clues = new ArrayList<>();
    }

    @Schema(description = "备注时间线中的一条")
    @Data
    public static class TimelineItem {
        private java.time.LocalDate date;
        private String dateText;
        @Schema(description = "receipt 收款、invoice 开票、sign 签约、won 中标、bid 投标、quote 报价、other 其他、ignore 忽略")
        private String kind;
        private String text;
        private java.math.BigDecimal amount;
        @Schema(description = "识别存疑，需要确认；存疑的条目不用于日期和金额")
        private Boolean doubtful;
        private String doubtReason;
        @Schema(description = "已人工修正")
        private Boolean fixed;
        @Schema(description = "本次导入用到了它的日期（如开票日期、签约日期）")
        private String usedFor;
        private String textHash;
    }

    @Schema(description = "备注中的待确认线索")
    @Data
    public static class ClueItem {
        @Schema(description = "fee_points 扣点（通道费）、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法、debt_promise 还款说法")
        private String type;
        private String text;
        private java.time.LocalDate date;
        @Schema(description = "扣点时为点数")
        private java.math.BigDecimal value;

        @Schema(description = "线索编号（真正导入后才有）")
        private Long id;
        @Schema(description = "pending 待确认、adopted 已采纳、ignored 已忽略")
        private String status;
        @Schema(description = "采纳后会做什么")
        private String suggestion;
        @Schema(description = "能否采纳")
        private Boolean adoptable;
        @Schema(description = "不能采纳的原因")
        private String blocker;
    }

    @Schema(description = "校验提示")
    @Data
    public static class Issue {
        @Schema(description = "error 错误、warn 警告、info 提示")
        private String level;
        @Schema(description = "similar_name 疑似同名")
        private String code;
        private String message;
        @Schema(description = "疑似同名：表里的写法")
        private String alias;
        @Schema(description = "疑似同名：已有的名称")
        private String candidate;
    }

    @Schema(description = "表里已没有的项目")
    @Data
    public static class MissingProject {
        private Long opportunityId;
        private String name;
        private String stage;
        @Schema(description = "是否可以标记丢单（已赢单的不行）")
        private Boolean canMarkLost;
    }
}
