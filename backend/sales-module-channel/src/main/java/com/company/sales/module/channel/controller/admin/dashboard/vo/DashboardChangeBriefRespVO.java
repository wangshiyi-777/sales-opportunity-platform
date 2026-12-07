package com.company.sales.module.channel.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台「晨会三分钟」：距上次浏览发生了什么（近 7 天增量）。
 *
 * <p>只给四类「真的动过钱或单」的事实，每类都带逐条明细（最多 6 条，够点进去看）：
 * 新签约 / 新到账 / 新逾期（这周新变成逾期的期次）/ 新丢单。
 *
 * <p>权限：查询走本账号可见范围（`businessGuard.visibility`）；
 * 到账金额只在具备合同查看能力时给出，否则只给条数——不让纯交付从增量里把价格读回来。
 */
@Schema(description = "管理后台 - 工作台近 7 天变化 Response VO")
@Data
public class DashboardChangeBriefRespVO {

    @Schema(description = "统计窗口：从哪一天开始（含），到今天是止")
    private LocalDate from;
    private LocalDate to;

    @Schema(description = "四类变化；没有变化的类不返回")
    private List<Item> items = new ArrayList<>();

    @Data
    public static class Item {
        /** signed 新签约 / received 新到账 / overdue 新逾期 / lost 新丢单 */
        private String kind;
        private String label;
        private Integer count;
        /** 金额合计；没有金额口径或没权限时为空 */
        private BigDecimal amount;
        /** 最多 6 条明细 */
        private List<Row> rows = new ArrayList<>();
        @Schema(description = "点「查看全部」时去哪：路由 + 可选筛选")
        private String route;
    }

    @Data
    public static class Row {
        private Long opportunityId;
        private String title;
        private String sub;
        private BigDecimal amount;
        private String date;
    }
}
