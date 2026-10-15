package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 留存利润台账：项目留存（自动算）+ 手工补记/支出，余额不抵扣欠款")
@Data
public class RetainedLedgerRespVO {
    private BigDecimal projectAmount = BigDecimal.ZERO;
    private BigDecimal inAmount = BigDecimal.ZERO;
    private BigDecimal outAmount = BigDecimal.ZERO;
    private BigDecimal balance = BigDecimal.ZERO;
    private List<ProjectItem> projects = new ArrayList<>();
    private List<Entry> entries = new ArrayList<>();

    @Data
    public static class ProjectItem {
        private Long opportunityId;
        private String opportunityName;
        private Long channelPartyId;
        private String channelName;
        private BigDecimal costPrice;
        private BigDecimal agreedPrice;
        private BigDecimal amount;
        @Schema(description = "excel 原表、derived 按约定价−成本价推算")
        private String origin;
    }

    @Data
    public static class Entry {
        private Long id;
        private Long channelPartyId;
        private String channelName;
        private Long opportunityId;
        private String opportunityName;
        @Schema(description = "in 补记、out 支出")
        private String direction;
        private BigDecimal amount;
        private LocalDate occurredDate;
        private String purpose;
        private String source;
        private String creator;
    }
}
