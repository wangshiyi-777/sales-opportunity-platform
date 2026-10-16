package com.company.sales.module.channel.controller.admin.partyrule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 合作底线规则 Response VO")
@Data
public class PartyRuleRespVO {

    private Long id;
    private Long channelPartyId;
    private String channelName;
    private String ruleType;
    private String ruleLabel;
    private BigDecimal threshold;
    private Boolean enabled;
    private String remark;
}
