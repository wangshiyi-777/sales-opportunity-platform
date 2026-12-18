package com.company.sales.module.channel.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 「项目」列表的筛选与分页。
 *
 * <p>一个商机就是一个项目：从线索一直到收完钱。原来的商机、合同、交付项目、应收都在这一张表里，
 * 按阶段切成几个视图（在谈 / 已签待交付 / 交付中 / 待收款 / 已结清 / 丢单）。
 */
@Schema(description = "管理后台 - 项目列表查询 Request VO")
@Data
public class ChannelProjectBoardReqVO {

    @Schema(description = "视图：all 全部、talking 在谈、signed 已签待交付、delivering 交付中、collecting 待收款、settled 已结清、lost 丢单")
    private String tab;

    @Schema(description = "关键字：项目名 / 渠道 / 客户")
    private String keyword;

    @Schema(description = "按渠道筛选")
    private Long channelPartyId;

    @Schema(description = "再筛：stuck 卡住 30 天以上、missing-price 缺价格、stale-follow 超 14 天未跟进、big-deal 大额重点单")
    private String flag;

    @Schema(description = "只看我负责的单（与「作战预设」里的「只看我负责」对应）")
    private Boolean mine;

    @Schema(description = "只列逾期未收的单")
    private Boolean overdueOnly;

    @Schema(description = "只看有里程碑超期的行")
    private Boolean milestoneOverdue;

    @Schema(description = "页码，从 1 开始")
    @Min(value = 1, message = "页码最小为 1")
    @Max(value = 1000000, message = "页码过大")
    private Integer pageNo = 1;

    @Schema(description = "每页条数")
    @Min(value = 1, message = "每页条数最小为 1")
    @Max(value = 500, message = "每页最多 500 条")
    private Integer pageSize = 20;
}
