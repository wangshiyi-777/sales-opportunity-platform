package com.company.sales.module.channel.controller.admin.partyhierarchy.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 渠道上级欠款汇总 Response VO")
@Data
public class PartyHierarchyDebtRespVO {

    @Schema(description = "上级渠道主体编号；为空表示未指定渠道")
    private Long channelPartyId;
    @Schema(description = "上级渠道主体名称")
    private String channelName;

    @Schema(description = "上级自身欠款（欠款−还款）")
    private BigDecimal ownOutstanding;
    @Schema(description = "下级渠道欠款合计")
    private BigDecimal childrenOutstanding;
    @Schema(description = "合计欠款（自身+下级）")
    private BigDecimal totalOutstanding;

    @Schema(description = "上级自身累计欠款")
    private BigDecimal ownOwed;
    @Schema(description = "上级自身已还款")
    private BigDecimal ownRepaid;
    @Schema(description = "下级累计欠款")
    private BigDecimal childrenOwed;
    @Schema(description = "下级已还款")
    private BigDecimal childrenRepaid;
    @Schema(description = "合计累计欠款")
    private BigDecimal totalOwed;
    @Schema(description = "合计已还款")
    private BigDecimal totalRepaid;

    @Schema(description = "上级自身项目数")
    private Integer ownProjectCount;
    @Schema(description = "下级项目数")
    private Integer childrenProjectCount;

    @Schema(description = "下级渠道明细")
    private List<ChildDebt> children = new ArrayList<>();

    @Schema(description = "下级渠道欠款")
    @Data
    public static class ChildDebt {
        private Long channelPartyId;
        private String channelName;
        private BigDecimal owedAmount;
        private BigDecimal repaidAmount;
        private BigDecimal outstandingAmount;
        private Integer projectCount;
    }
}
