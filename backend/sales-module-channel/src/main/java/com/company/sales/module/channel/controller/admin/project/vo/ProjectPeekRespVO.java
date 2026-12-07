package com.company.sales.module.channel.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 看板右侧「速览分栏」一屏要的东西。
 *
 * <p>列表行已经带金额（并且已经按本单关系脱敏），速览抽屉里直接复用那一行，
 * 这里只补列表没有的：最近几条跟进、未完成待办、里程碑进度。
 * 这样价格口径只有一处，不会出现列表和抽屉显示两个数。
 */
@Schema(description = "管理后台 - 项目看板速览 Response VO")
@Data
public class ProjectPeekRespVO {

    @Schema(description = "商机编号")
    private Long opportunityId;
    private String name;
    private String code;
    private String stageLabel;

    @Schema(description = "四格阶段条状态：talk / sign / deliver / collect -> done / doing / stuck / todo")
    private Map<String, String> segments = new HashMap<>();

    @Schema(description = "当前里程碑名")
    private String currentMilestone;
    @Schema(description = "当前里程碑超期天数")
    private Integer milestoneOverdueDays;

    @Schema(description = "里程碑完成数 / 总数；未立项时为 0/0")
    private Integer milestoneDone = 0;
    private Integer milestoneTotal = 0;

    @Schema(description = "速览用的关键金额（已按本单关系脱敏，脱敏后为 null）")
    private BigDecimal contractAmount;
    private BigDecimal invoicedAmount;
    private BigDecimal receivedAmount;
    private BigDecimal owedAmount;
    private BigDecimal overdueAmount;

    @Schema(description = "最近 3 条跟进（正文已按关系脱敏）")
    private List<FollowUp> followUps = new ArrayList<>();

    @Schema(description = "未完成待办（交付事项 + 风险提醒），最多 6 条")
    private List<Task> tasks = new ArrayList<>();

    @Data
    public static class FollowUp {
        private Long id;
        private String authorName;
        private LocalDateTime occurredTime;
        private String method;
        private String content;
        private String nextAction;
        private LocalDateTime nextFollowUpTime;
    }

    @Data
    public static class Task {
        private Long id;
        private String title;
        @Schema(description = "delivery_item 交付事项 / risk 风险待办")
        private String kind;
        private LocalDateTime dueDate;
        @Schema(description = "已逾期天数，未逾期为 null")
        private Integer overdueDays;
        private String ownerName;
        private String status;
    }
}
