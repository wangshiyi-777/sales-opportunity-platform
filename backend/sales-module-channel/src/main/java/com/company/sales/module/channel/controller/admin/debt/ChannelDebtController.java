package com.company.sales.module.channel.controller.admin.debt;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionChannelRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtBatchResultVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtExemptReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtPriceBatchReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.MissingPriceRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.RetainedEntrySaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.RetainedLedgerRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 电信欠款")
@RestController
@RequestMapping("/channel/debt")
@Validated
public class ChannelDebtController {

    @Resource
    private ChannelDebtService debtService;

    @Resource
    private com.company.sales.module.channel.service.debt.ChannelDebtForecastService forecastService;

    @Resource
    private com.company.sales.module.channel.service.debt.ChannelDebtOverviewService overviewService;

    @GetMapping("/overview")
    @Operation(summary = "电信欠款页一次取齐：汇总、按渠道、按项目、还款、通道费、卡了多久、账龄、催款、核销、预测、画像")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.debt.vo.DebtOverviewRespVO> overview(
            @RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(overviewService.get(channelPartyId));
    }

    @GetMapping("/forecast")
    @Operation(summary = "回款预测：未来若干月的计划/承诺回款与风险项")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.debt.vo.DebtForecastRespVO> forecast(
            @RequestParam(value = "months", required = false) Integer months,
            @RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(forecastService.forecast(months, channelPartyId));
    }

    @GetMapping("/summary")
    @Operation(summary = "电信欠款汇总：开发成本差额、实际收款差额、已还、还欠，以及合同总额/已收/未收")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<DebtSummaryRespVO> summary(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(debtService.summary(channelPartyId));
    }

    @GetMapping("/by-channel")
    @Operation(summary = "按渠道汇总欠款：项目按主渠道归属，还款按登记的渠道冲减")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtSummaryRespVO>> byChannel() {
        return success(debtService.byChannel());
    }

    @PostMapping("/simulate")
    @Operation(summary = "接单影响预估（只读）：本项目差额、渠道欠款接单前后、历史压价与底线提示")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.debt.vo.DebtSimulateRespVO> simulate(
            @Valid @RequestBody com.company.sales.module.channel.controller.admin.debt.vo.DebtSimulateReqVO request) {
        return success(debtService.simulate(request));
    }

    @GetMapping("/projects")
    @Operation(summary = "按项目列出三价与两项差额")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtProjectRespVO>> projects(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(debtService.projects(channelPartyId));
    }

    @GetMapping("/repayment/list")
    @Operation(summary = "电信还款记录")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtRepaymentRespVO>> repayments() {
        return success(debtService.repayments());
    }

    @PostMapping("/repayment/create")
    @Operation(summary = "登记电信还款（冲减欠款总额）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> createRepayment(@Valid @RequestBody DebtRepaymentSaveReqVO request) {
        return success(debtService.createRepayment(request));
    }

    @DeleteMapping("/repayment/delete")
    @Operation(summary = "删除电信还款记录")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> deleteRepayment(@RequestParam("id") Long id) {
        debtService.deleteRepayment(id);
        return success(true);
    }

    // ============================== 回款通道费 ==============================

    @GetMapping("/fee/list")
    @Operation(summary = "回款通道费明细（季总扣费），可按商机或回款通道筛选")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<CollectionFeeRespVO>> fees(@RequestParam(value = "opportunityId", required = false) Long opportunityId,
                                                       @RequestParam(value = "collectionPartyId", required = false) Long collectionPartyId) {
        return success(debtService.fees(opportunityId, collectionPartyId));
    }

    @PostMapping("/fee/create")
    @Operation(summary = "登记回款通道费（单独留存，不计欠款）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> createFee(@Valid @RequestBody CollectionFeeSaveReqVO request) {
        return success(debtService.createFee(request));
    }

    @DeleteMapping("/fee/delete")
    @Operation(summary = "删除回款通道费")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> deleteFee(@RequestParam("id") Long id) {
        debtService.deleteFee(id);
        return success(true);
    }

    @GetMapping("/collection-channels")
    @Operation(summary = "按回款通道汇总：经该通道回款的项目、合同额、已收、通道费（含按年）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<CollectionChannelRespVO>> collectionChannels() {
        return success(debtService.collectionChannels());
    }

    // ============================== 补齐缺价格 ==============================

    @GetMapping("/missing-prices")
    @Operation(summary = "缺价格的项目（欠款可能少算），含已标记不计欠款的项目")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<MissingPriceRespVO>> missingPrices(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(debtService.missingPrices(channelPartyId));
    }

    @PutMapping("/prices-batch")
    @Operation(summary = "批量保存成本价/约定价（逐个提交，返回每个项目的结果）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<List<DebtBatchResultVO>> updatePricesBatch(@Valid @RequestBody DebtPriceBatchReqVO request) {
        return success(debtService.updatePricesBatch(request.getItems()));
    }

    @PutMapping("/exempt")
    @Operation(summary = "设置或取消「不计欠款」")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<Boolean> setExempt(@Valid @RequestBody DebtExemptReqVO request) {
        debtService.setExempt(request);
        return success(true);
    }

    // ============================== 留存利润 ==============================

    @GetMapping("/retained")
    @Operation(summary = "留存利润台账：项目留存（自动算）+ 手工补记/支出")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<RetainedLedgerRespVO> retained(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(debtService.retainedLedger(channelPartyId));
    }

    @PostMapping("/retained/create")
    @Operation(summary = "登记留存利润支出（如商务费）或补记")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> createRetained(@Valid @RequestBody RetainedEntrySaveReqVO request) {
        return success(debtService.createRetained(request));
    }

    @DeleteMapping("/retained/delete")
    @Operation(summary = "删除留存利润手工记录")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> deleteRetained(@RequestParam("id") Long id) {
        debtService.deleteRetained(id);
        return success(true);
    }
}
