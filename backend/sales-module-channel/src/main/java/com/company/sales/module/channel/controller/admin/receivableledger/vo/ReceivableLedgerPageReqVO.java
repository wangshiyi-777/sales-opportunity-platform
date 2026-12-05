package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import com.company.sales.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 回款台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceivableLedgerPageReqVO extends PageParam {

    @Schema(description = "筛选：all 全部未收齐、signed_not_invoiced 签了未开票、invoiced_not_received 开票未收、overdue 逾期")
    private String focus;

    @Schema(description = "渠道主体编号")
    private Long channelPartyId;

    @Schema(description = "关键字：商机名称或合同编号")
    private String keyword;

    @Schema(description = "只看从没催过的单（既没有催款日志也没有跟进记录）")
    private Boolean neverTouched;

    @Schema(description = "只看 90 天以上的老逾期（最早到期日在 90 天前且仍未收清），与汇总里「其中 90 天以上」同一口径")
    private Boolean over90;

}
