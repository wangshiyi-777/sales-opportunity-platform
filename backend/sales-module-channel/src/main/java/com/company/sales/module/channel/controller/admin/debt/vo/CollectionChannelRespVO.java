package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 回款通道汇总（如经季总回款的项目与通道费）")
@Data
public class CollectionChannelRespVO {
    private Long collectionPartyId;
    private String collectionPartyName;
    @Schema(description = "经该通道回款的项目数")
    private Integer projectCount;
    @Schema(description = "这些项目的合同额合计")
    private BigDecimal contractAmount;
    @Schema(description = "这些项目的已收合计")
    private BigDecimal receivedAmount;
    private BigDecimal contractFeeAmount;
    private BigDecimal receiptFeeAmount;
    @Schema(description = "通道费合计")
    private BigDecimal feeAmount;
    @Schema(description = "按年统计的通道费")
    private List<YearAmount> years = new ArrayList<>();

    @Data
    public static class YearAmount {
        private Integer year;
        private BigDecimal amount;
    }
}
