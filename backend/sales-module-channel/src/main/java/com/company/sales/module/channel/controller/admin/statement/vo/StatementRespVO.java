package com.company.sales.module.channel.controller.admin.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 渠道对账单")
@Data
public class StatementRespVO {
    private Long id;
    private String statementNo;
    private Long channelPartyId;
    private String channelName;
    private LocalDate asOfDate;
    private BigDecimal totalOwed;
    @Schema(description = "draft 草稿、sent 已发出、confirmed 对方确认、disputed 有异议、void 作废")
    private String status;
    private LocalDateTime sentTime;
    private LocalDate confirmedDate;
    private String confirmBy;
    private String confirmFileIds;
    private String disputeNote;
    private String creator;
    private LocalDateTime createTime;
    @Schema(description = "生成时冻结的内容（列表接口不返回）")
    private Map<String, Object> snapshot;
}
