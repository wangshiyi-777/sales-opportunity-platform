package com.company.sales.module.channel.controller.admin.debt.vo;

import com.company.sales.module.channel.controller.admin.partyhealth.vo.PartyHealthRespVO;
import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyProfileRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 电信欠款页一次取齐的全部数据 Response VO")
@Data
public class DebtOverviewRespVO {

    @Schema(description = "全部渠道汇总")
    private DebtSummaryRespVO total;
    @Schema(description = "当前渠道汇总；未选渠道时与 total 相同")
    private DebtSummaryRespVO summary;
    @Schema(description = "按渠道汇总（渠道切换条）")
    private List<DebtSummaryRespVO> channels;
    @Schema(description = "按项目")
    private List<DebtProjectRespVO> projects;
    private List<DebtRepaymentRespVO> repayments;
    private List<CollectionChannelRespVO> collectionChannels;
    private List<CollectionFeeRespVO> fees;
    @Schema(description = "卡了多久")
    private List<StuckDealRespVO> stuckDeals;
    @Schema(description = "欠款账龄")
    private List<DebtAgingRespVO> aging;
    @Schema(description = "催款日志")
    private List<CollectionLogRespVO> collectionLogs;
    @Schema(description = "坏账核销")
    private List<WriteoffRespVO> writeoffs;
    @Schema(description = "回款预测（未来 3 个月）")
    private DebtForecastRespVO forecast;
    @Schema(description = "渠道画像；未选具体渠道时为空")
    private PartyProfileRespVO profile;
    @Schema(description = "渠道健康度；未选具体渠道时为空")
    private PartyHealthRespVO health;
}
