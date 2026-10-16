package com.company.sales.module.channel.controller.admin.yearsnapshot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 年度结账快照 Response VO")
@Data
public class YearSnapshotRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "年度")
    private Integer year;
    @Schema(description = "合同额（截至年末）")
    private BigDecimal contractAmount;
    @Schema(description = "回款额（截至年末）")
    private BigDecimal receivedAmount;
    @Schema(description = "电信欠款（截至年末）")
    private BigDecimal outstandingAmount;
    @Schema(description = "未收（截至年末）")
    private BigDecimal unpaidAmount;
    @Schema(description = "明细快照 JSON")
    private String snapshot;
    @Schema(description = "冻结时间")
    private LocalDateTime freezeTime;
    @Schema(description = "冻结人")
    private String creator;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
