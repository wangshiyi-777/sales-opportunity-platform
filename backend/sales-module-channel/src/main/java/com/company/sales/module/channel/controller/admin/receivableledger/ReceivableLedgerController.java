package com.company.sales.module.channel.controller.admin.receivableledger;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerChaseRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerInvoiceNoRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerInvoicePlanRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPlanStatsRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerSummaryRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerUnallocatedRespVO;
import com.company.sales.module.channel.service.receivableledger.ChannelReceivableLedgerService;
import com.company.sales.module.channel.service.receivableledger.ChannelReceivablePlanStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 回款台账")
@RestController
@RequestMapping("/channel/receivable-ledger")
@Validated
public class ReceivableLedgerController {

    @Resource
    private ChannelReceivableLedgerService ledgerService;
    @Resource
    private ChannelReceivablePlanStatsService planStatsService;

    @GetMapping("/list")
    @Operation(summary = "回款台账列表（每行一份已签本方合同）")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<PageResult<ReceivableLedgerRespVO>> list(@Valid ReceivableLedgerPageReqVO request) {
        return success(ledgerService.list(request));
    }

    @GetMapping("/summary")
    @Operation(summary = "回款台账汇总（合同额/已收/开票未收/逾期 + 各筛选条数）")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<ReceivableLedgerSummaryRespVO> summary() {
        return success(ledgerService.summary());
    }

    @GetMapping("/plan-stats")
    @Operation(summary = "应收计划真实逾期与没定收款日统计（F-25，如实区分，不改业务口径）")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<ReceivableLedgerPlanStatsRespVO> planStats() {
        return success(planStatsService.planStats());
    }

    @GetMapping("/unallocated")
    @Operation(summary = "到账未核销（按到账记录）")
    @Parameter(name = "channelPartyId", description = "渠道主体编号")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<List<ReceivableLedgerUnallocatedRespVO>> unallocated(
            @RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(ledgerService.unallocated(channelPartyId));
    }

    @GetMapping("/invoice-no-missing")
    @Operation(summary = "发票号待补（导入补登的发票）")
    @Parameter(name = "channelPartyId", description = "渠道主体编号")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<List<ReceivableLedgerInvoiceNoRespVO>> invoiceNoMissing(
            @RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(ledgerService.invoiceNoMissing(channelPartyId));
    }

    @GetMapping("/chase-draft")
    @Operation(summary = "单行一键催办：按真实应收期次与发票号生成催办话术（只读，不落库）；传合同号或商机号二选一")
    @Parameter(name = "contractId", description = "本方合同编号；与 opportunityId 二选一")
    @Parameter(name = "opportunityId", description = "商机编号：取该商机最新已签本方合同；与 contractId 二选一")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<ReceivableLedgerChaseRespVO> chaseDraft(
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "opportunityId", required = false) Long opportunityId) {
        if (contractId != null) {
            return success(ledgerService.chaseDraft(contractId));
        }
        if (opportunityId != null) {
            return success(ledgerService.chaseDraftByOpportunity(opportunityId));
        }
        throw new com.company.sales.framework.common.exception.ServiceException(
                com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                "请传合同编号或商机编号");
    }

    @GetMapping("/invoice-plans")
    @Operation(summary = "开票前选择应收计划：该合同生效中的计划列表")
    @Parameter(name = "contractId", description = "本方合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<List<ReceivableLedgerInvoicePlanRespVO>> invoicePlans(@RequestParam("contractId") Long contractId) {
        return success(ledgerService.invoicePlans(contractId));
    }

    @PostMapping("/full-plan")
    @Operation(summary = "签了未开票但无计划时，按合同额补建一期全款应收计划，返回计划编号")
    @Parameter(name = "contractId", description = "本方合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:create')")
    public CommonResult<Long> createFullPlan(@RequestParam("contractId") Long contractId) {
        return success(ledgerService.createFullPlan(contractId));
    }

}
