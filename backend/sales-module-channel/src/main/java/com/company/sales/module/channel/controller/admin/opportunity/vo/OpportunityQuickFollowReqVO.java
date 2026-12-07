package com.company.sales.module.channel.controller.admin.opportunity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 看板行内直改「下一步动作 / 计划跟进日」的轻量请求。
 *
 * <p>比整张跟进表单少得多：只改这两格时，不逼商务填沟通方式、联系人、正文。
 * 服务端会把它落成一条跟进留痕，并把商机的 next_action / next_follow_up_time 同步过去。
 */
@Schema(description = "管理后台 - 看板行内直改下一步与计划跟进日 Request VO")
@Data
public class OpportunityQuickFollowReqVO {

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "商机编号不能为空")
    @Positive(message = "商机编号不合法")
    private Long opportunityId;

    @Schema(description = "下一步动作（清空时传空串，表示这一单暂时没有下一步）", example = "催季总走采购流程")
    @Size(max = 1000, message = "下一步动作长度超限")
    private String nextAction;

    @Schema(description = "计划跟进日（只到天）", example = "2026-12-10")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate nextFollowUpDate;

    @Schema(description = "留痕说明（可空，缺省由服务端按动作生成）", example = "客户确认本周内出方案")
    @Size(max = 500, message = "说明长度超限")
    private String note;

    /** 两个格子至少要动一个，否则这次请求没有任何意义 */
    public boolean hasChange() {
        return (nextAction != null && !nextAction.isBlank()) || nextFollowUpDate != null;
    }
}
