package com.company.sales.module.channel.controller.admin.evidence.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 价格凭证")
@Data
public class PriceEvidenceRespVO {
    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private String priceType;
    private BigDecimal amount;
    private String evidenceType;
    private LocalDate occurredDate;
    private String counterpart;
    private String content;
    private String fileIds;
    @Schema(description = "保存时计算的哈希，保存后不变")
    private String contentHash;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
    @Schema(description = "与商机当前价格不一致")
    private Boolean mismatch;

    @Schema(description = "最近一次存证时间，未存证为空")
    private LocalDateTime stampedTime;
}
