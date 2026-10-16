package com.company.sales.module.channel.controller.admin.handover.vo;

import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 一键交接包 Response VO（聚合，不落库）")
@Data
public class HandoverPackageRespVO {

    @Schema(description = "渠道主体编号，为空表示全部渠道")
    private Long channelPartyId;

    @Schema(description = "渠道名称")
    private String channelName;

    @Schema(description = "统计日期")
    private LocalDate asOfDate;

    @Schema(description = "现状摘要")
    private HandoverStatusVO status;

    @Schema(description = "按渠道/项目的欠款明细")
    private List<HandoverDebtVO> debts = new ArrayList<>();

    @Schema(description = "未兑现的还款承诺")
    private List<HandoverPromiseVO> promises = new ArrayList<>();

    @Schema(description = "对接人")
    private List<HandoverContactVO> contacts = new ArrayList<>();

    @Schema(description = "近期催款日志")
    private List<CollectionLogRespVO> recentLogs = new ArrayList<>();
}
