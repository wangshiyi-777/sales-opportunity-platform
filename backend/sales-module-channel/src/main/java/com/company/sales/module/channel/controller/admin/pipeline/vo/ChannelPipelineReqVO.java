package com.company.sales.module.channel.controller.admin.pipeline.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 业务链路查询 Request VO")
@Data
public class ChannelPipelineReqVO {

    @Schema(description = "查询类型：unsigned_contract 未签合同、signed_not_invoiced 签了没开票、invoiced_not_received 开票未收款、"
            + "overdue_receivable 逾期回款、stale_opportunity 停滞商机、won_not_signed 赢单未签本方合同、signed_not_received 已签未收完款、pending_sign 待签合同、unplanned_receivable 未排应收",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "查询类型不能为空")
    private String type;

    @Schema(description = "只看我负责的")
    private Boolean mine;

    @Schema(description = "按负责人筛选")
    private Long ownerUserId;

    @Schema(description = "商机名称关键字")
    private String keyword;

    @Schema(description = "渠道主体（合同结算渠道或商机主渠道）")
    private Long channelPartyId;

    @Schema(description = "停滞天数阈值，仅 stale_opportunity 使用，默认 14")
    @Min(value = 1, message = "天数至少为 1")
    @Max(value = 365, message = "天数不能超过 365")
    private Integer days;

    @Schema(description = "最多返回条数，默认 100")
    @Min(value = 1, message = "条数至少为 1")
    @Max(value = 500, message = "条数不能超过 500")
    private Integer limit;
}
