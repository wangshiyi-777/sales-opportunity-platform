package com.company.sales.module.channel.controller.admin.receivableplan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 录本方合同时「按付款比例一键排多期应收」的批次请求。
 *
 * <p>为什么要整批而不是前端逐期调创建接口：
 * 逐期调的时候中途失败会留下半套分期（对账时最难处理的那种），
 * 而且每期各记一条「创建应收计划」事件，一眼看不出这是同一份合同的一次性安排。
 */
@Schema(description = "管理后台 - 按分期模板一次生成本方合同应收计划 Request VO")
@Data
public class ReceivablePlanTemplateReqVO {

    @Schema(description = "本方合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "合同编号不能为空")
    @Positive(message = "合同编号不合法")
    private Long contractId;

    @Schema(description = "各期（至少一期，顺序即期次）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少要排一期")
    @Valid
    private List<Item> rows;

    @Data
    public static class Item {
        @Schema(description = "期次（从 1 开始，本批内唯一）", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "期次不能为空")
        @Positive(message = "期次不合法")
        private Integer installmentNo;

        @Schema(description = "应收款项名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "首付款")
        @NotBlank(message = "款项名称不能为空")
        @Size(max = 200, message = "款项名称长度超限")
        private String name;

        @Schema(description = "本期金额（元，两位小数）", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "本期金额不能为空")
        private BigDecimal amount;

        @Schema(description = "触发依据：signing 签约即收 / acceptance 验收后收 / date 按日期")
        @NotBlank(message = "触发依据不能为空")
        private String triggerType;

        @Schema(description = "这一期对应「哪件事做完才收」的说明")
        @Size(max = 1000, message = "触发说明长度超限")
        private String triggerDescription;
    }
}
