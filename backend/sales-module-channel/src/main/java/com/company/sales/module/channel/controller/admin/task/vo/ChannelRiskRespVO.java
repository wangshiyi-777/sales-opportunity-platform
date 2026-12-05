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
    /** 静默指纹（kind|targetType|targetId|dueTime），由后端生成，前端原样回传 */
    private String fingerprint;
    /** 收款类待办（逾期回款/开票未收）对应的本方合同编号，点「催办」直接带出；其他类型为空 */
    private Long contractId;
    /** 收款类待办的应收金额（元），其余为空 */
    private java.math.BigDecimal amount;
    /** 这单上次有人动（跟进/改状态/合同/收款）是几天前；从没动过时为可登记起始日起算的空值 */
    private Integer daysSinceProgress;
    /** 最近一次跟进的方式（如「上次电话」）；没有跟进过为空 */
    private String lastTouchSummary;
}
