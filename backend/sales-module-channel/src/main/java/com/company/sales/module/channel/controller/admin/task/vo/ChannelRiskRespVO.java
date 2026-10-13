package com.company.sales.module.channel.controller.admin.task.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ChannelRiskRespVO {
    private Long ruleId;
    private Long opportunityId;
    private Long targetId;
    private Long ownerUserId;
    private String targetType;
    private String kind;
    private String title;
    private LocalDateTime dueTime;
    private String dedupKey;
}
