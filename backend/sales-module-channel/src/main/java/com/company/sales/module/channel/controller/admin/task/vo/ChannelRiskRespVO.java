package com.company.sales.module.channel.controller.admin.task.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ChannelRiskRespVO {
    private Long ruleId;
    /** 商机编号；渠道级风险（还款承诺、诉讼时效）为空 */
    private Long opportunityId;
    /** 渠道主体编号，渠道级风险使用 */
    private Long channelPartyId;
    private Long targetId;
    private Long ownerUserId;
    private String targetType;
    private String kind;
    private String title;
    private LocalDateTime dueTime;
    private String dedupKey;
}
