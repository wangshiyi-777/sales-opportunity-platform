package com.company.sales.module.channel.controller.admin.datacheck.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 数据自检摘要 Response VO")
@Data
public class DataCheckSummaryRespVO {

    @Schema(description = "统计日期")
    private LocalDate asOfDate;

    @Schema(description = "商机数")
    private Long opportunityCount;

    @Schema(description = "合同数")
    private Long contractCount;

    @Schema(description = "到账流水数")
    private Long receiptCount;

    @Schema(description = "还款承诺数")
    private Long promiseCount;

    @Schema(description = "催款日志数")
    private Long collectionLogCount;

    @Schema(description = "自检项：计数为 0 表示该项已达标")
    private List<CheckItem> checks = new ArrayList<>();

    @Schema(description = "自检项")
    @Data
    public static class CheckItem {

        @Schema(description = "标识")
        private String key;

        @Schema(description = "名称")
        private String label;

        @Schema(description = "数量")
        private Long count;

        @Schema(description = "级别：ok 达标、warn 需补录")
        private String level;

        @Schema(description = "说明与建议")
        private String hint;
        @Schema(description = "这批项目涉及金额（仅欠款权限有值）")
        private java.math.BigDecimal amount;
    }
}
