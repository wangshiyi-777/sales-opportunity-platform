package com.company.sales.module.channel.controller.admin.push.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 我的推送摘要（站内，可带金额明细）。
 *
 * <p>Webhook 正文只给「类型中文名 + 项目名 + 到期日/逾期天数 + 站内链接」，金额仅在此处下发。
 */
@Schema(description = "管理后台 - 我的推送摘要")
@Data
public class ChannelPushDigestRespVO {

    @Schema(description = "推送正文（零金额，与 Webhook 一致）")
    private String text;

    @Schema(description = "待办总条数")
    private Integer itemCount;

    @Schema(description = "分组明细")
    private List<Group> groups;

    @Schema(description = "一个分组")
    @Data
    public static class Group {
        @Schema(description = "分组键：collect_due / milestone_overdue / debt_promise_due / own_contract_unsigned")
        private String key;
        @Schema(description = "分组中文名")
        private String title;
        @Schema(description = "该组待办")
        private List<Item> items;
    }

    @Schema(description = "一条待办")
    @Data
    public static class Item {
        @Schema(description = "内部待办编号")
        private Long taskId;
        @Schema(description = "风险类型编码")
        private String kind;
        @Schema(description = "风险类型中文名")
        private String kindLabel;
        @Schema(description = "商机编号，渠道级为空")
        private Long opportunityId;
        @Schema(description = "项目名")
        private String opportunityName;
        @Schema(description = "到期日")
        private LocalDate dueDate;
        @Schema(description = "逾期天数（未逾期为 0）")
        private Integer daysLate;
        @Schema(description = "金额（元），仅站内明细下发，Webhook 不带")
        private BigDecimal amount;
    }
}
