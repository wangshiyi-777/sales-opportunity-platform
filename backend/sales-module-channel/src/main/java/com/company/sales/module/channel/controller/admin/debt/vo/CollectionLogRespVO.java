package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 催款日志 Response VO")
@Data
public class CollectionLogRespVO {

    private Long id;
    private Long channelPartyId;
    private String channelName;
    private Long opportunityId;
    private String opportunityName;
    private Long contactId;
    private String contactName;
    private LocalDate logDate;
    private String way;
    private String result;
    private String nextAction;
    private LocalDate nextDate;
    private String content;
    private String fileIds;
    private String creator;
    private LocalDateTime createTime;
}
