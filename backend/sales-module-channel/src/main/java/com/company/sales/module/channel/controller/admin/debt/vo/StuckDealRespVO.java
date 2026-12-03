package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 卡住的项目（赢单未签 / 签了未收）Response VO")
@Data
public class StuckDealRespVO {

    /** unsigned_contract 赢单未签本方合同；signed_not_received 已签未收完 */
    private String type;
    private Long opportunityId;
    private String opportunityName;
    private String stage;
    private Long channelPartyId;
    private String channelName;
    private BigDecimal contractAmount;
    private BigDecimal receivedAmount;
    private BigDecimal unpaidAmount;
    /** 卡住天数：赢单未签取赢单日；签了未收取合同签署日 */
    private Integer stuckDays;
    /** 最近真实进展（跟进或事件）距今天数 */
    private Integer daysSinceProgress;
    private LocalDate sinceDate;
    private String ownerName;
    /** 已签未收时对应的本方合同编号，供「一键催办」直接带出 */
    private Long contractId;
}
