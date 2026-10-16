package com.company.sales.module.channel.controller.admin.projectcost.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目实际成本 Response VO")
@Data
public class ProjectCostRespVO {

    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private String costType;
    private BigDecimal amount;
    private BigDecimal manDays;
    private BigDecimal unitPrice;
    private LocalDate occurredDate;
    private String payee;
    private String remark;
    private String fileIds;
    private String creator;
    private LocalDateTime createTime;
}
