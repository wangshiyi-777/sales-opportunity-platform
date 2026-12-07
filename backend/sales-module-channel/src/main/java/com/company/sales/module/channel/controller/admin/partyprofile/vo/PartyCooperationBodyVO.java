package com.company.sales.module.channel.controller.admin.partyprofile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 渠道「历史合作体质」一行客观事实（选渠道时 / 项目详情渠道名旁用）。
 *
 * <p>只给能算出来的事实，不算出来就留空，前端显示「暂无历史」而不是 0：
 *  - 合作过几单（有已签本方合同的商机数）；
 *  - 赢单后平均几天补签本方合同（上游已定 → 本方签约）；
 *  - 开票后平均几天回款（每张有核销的发票，从开票日到最后一笔核销的间隔）。
 *
 * <p>{@code currentDebt} 只在当前账号有 {@code channel:debt:query} 时由服务端填，
 * 没有权限时字段物理不返回（null），而不是前端藏起来。
 */
@Schema(description = "管理后台 - 渠道历史合作体质 Response VO")
@Data
public class PartyCooperationBodyVO {

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "合作过的单数（有已签本方合同的商机数）")
    private Integer dealCount;
    @Schema(description = "赢单后平均几天补签本方合同；样本不足或没有数据时为空")
    private BigDecimal avgSignDelayDays;
    @Schema(description = "开票后平均几天回款；样本不足时为空")
    private BigDecimal avgCollectDays;
    @Schema(description = "承诺兑现率（0~1），样本不足时为空")
    private BigDecimal promiseFulfillRate;
    @Schema(description = "当前累计还欠（元）；无 channel:debt:query 时为空")
    private BigDecimal currentDebt;

    @Schema(description = "补签天数的样本量；太少时前端不说「平均」")
    private Integer signSampleCount;
    @Schema(description = "回款天数的样本量")
    private Integer collectSampleCount;
}
