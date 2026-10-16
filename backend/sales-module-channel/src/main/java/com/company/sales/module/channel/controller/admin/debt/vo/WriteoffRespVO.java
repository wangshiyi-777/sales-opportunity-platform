package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 坏账核销 Response VO")
@Data
public class WriteoffRespVO {

    private Long id;
    private Long channelPartyId;
    private String channelName;
    private Long opportunityId;
    private String opportunityName;
    private BigDecimal amount;
    private String reason;
    private String approveNote;
    private LocalDate writeoffDate;
    private String fileIds;
    private String creator;
    private LocalDateTime createTime;
}
