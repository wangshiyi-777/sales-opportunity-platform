package com.company.sales.module.channel.controller.admin.opportunity;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.opportunity.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.service.opportunity.OpportunityService;

@Tag(name = "管理后台 - 渠道商机")
@RestController
@RequestMapping("/channel/opportunity")
@Validated
public class OpportunityController {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private OpportunityService opportunityService;

    @Resource
    private com.company.sales.module.channel.service.followup.FollowUpService followUpService;

    @Resource
    private com.company.sales.module.channel.service.opportunity.ChannelWinCardService winCardService;

    @Resource
    private com.company.sales.module.channel.service.opportunity.ChannelOpportunityAssociationService associationService;

    @Resource
    private com.company.sales.module.channel.service.amount.ChannelAmountService amountService;

    @Resource
    private com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService insightService;

    @PutMapping("/share")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:share')")
    public CommonResult<Boolean> share(@Valid @RequestBody OpportunityShareReqVO request) {
        associationService.share(request);
        return success(true);
    }

    @PutMapping("/link-party")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:relate')")
    public CommonResult<Boolean> linkParty(@Valid @RequestBody com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO request) {
        associationService.linkParty(request);
        return success(true);
    }

    @PostMapping("/create")
    @Operation(summary = "创建渠道商机")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:create')")
    public CommonResult<Long> createOpportunity(@Valid @RequestBody OpportunitySaveReqVO reqVO) {
        return success(opportunityService.createOpportunity(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新渠道商机")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<Boolean> updateOpportunity(@Valid @RequestBody OpportunitySaveReqVO reqVO) {
        opportunityService.updateOpportunity(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除渠道商机（cascade=true 时连带删除其下跟进/需求/方案/报价/合同/项目/到账/任务等）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:delete')")
    public CommonResult<Boolean> deleteOpportunity(@RequestParam("id") Long id,
                                                   @RequestParam(value = "cascade", defaultValue = "false") Boolean cascade) {
        opportunityService.deleteOpportunity(id, Boolean.TRUE.equals(cascade));
        return success(true);
    }

    @PutMapping("/change-stage")
    @Operation(summary = "推进渠道商机阶段")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:change-stage')")
    public CommonResult<Boolean> changeStage(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        opportunityService.changeStage(request);
        return success(true);
    }

    @GetMapping("/win-card")
    @Operation(summary = "读取拿单作战卡（把握度 / 卡点 / 决策人 / 竞品）")
    @Parameter(name = "id", description = "商机编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<com.company.sales.module.channel.service.opportunity.ChannelWinCardService.WinCard> winCard(
            @RequestParam("id") Long id) {
        return success(winCardService.read(id));
    }

    @PutMapping("/win-card")
    @Operation(summary = "保存拿单作战卡")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<Boolean> saveWinCard(
            @Valid @RequestBody com.company.sales.module.channel.service.opportunity.ChannelWinCardService.WinCardRequest request) {
        winCardService.save(request);
        return success(true);
    }

    @PutMapping("/update-prices")
    @Operation(summary = "修改商机成本价/约定价（任意阶段）")
    @PreAuthorize("@ss.hasPermission('channel:finance:secret')")
    public CommonResult<Boolean> updatePrices(@Valid @RequestBody OpportunityPriceReqVO request) {
        opportunityService.updatePrices(request);
        return success(true);
    }

    @PutMapping("/update-settlement")
    @Operation(summary = "修改商机结算方式/回款通道（任意阶段）")
    @PreAuthorize("@ss.hasPermission('channel:finance:secret')")
    public CommonResult<Boolean> updateSettlement(@Valid @RequestBody com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO request) {
        opportunityService.updateSettlement(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得渠道商机")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<OpportunityRespVO> getOpportunity(@RequestParam("id") Long id) {
        OpportunityDO opportunity = opportunityService.getOpportunity(id);
        return success(priceMasker.maskFor(BeanUtils.toBean(opportunity, OpportunityRespVO.class), id));
    }

    @GetMapping("/chain-status")
    @Operation(summary = "批量获得商机业务链路状态（合同/开票/回款进度）")
    @Parameter(name = "ids", description = "商机编号列表，最多 200 个", required = true, example = "1,2")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<OpportunityChainStatusRespVO>> getChainStatus(@RequestParam("ids") List<Long> ids) {
        // F-04：按「这一单」的关系逐行脱敏，兼职/纯交付看不到同事单的合同与回款
        return success(amountService.chainStatus(ids).stream()
                .map(vo -> priceMasker.maskFor(vo, vo.getOpportunityId())).toList());
    }

    @GetMapping("/insight")
    @Operation(summary = "批量获得商机洞察（欠款/卡了几天/风险/线索）")
    @Parameter(name = "ids", description = "商机编号列表", required = true, example = "1,2")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<OpportunityInsightRespVO>> getInsight(@RequestParam("ids") List<Long> ids) {
        // F-04：按「这一单」的关系逐行脱敏（欠款属底账，非商务关系一律抹掉）
        return success(insightService.insights(ids).stream()
                .map(vo -> priceMasker.maskFor(vo, vo.getOpportunityId())).toList());
    }

    @PutMapping("/quick-follow")
    @Operation(summary = "看板行内直改下一步动作/计划跟进日（自动记一条跟进留痕）")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:create')")
    public CommonResult<Boolean> quickFollow(@Valid @RequestBody OpportunityQuickFollowReqVO request) {
        return success(followUpService.quickFollow(request) != null);
    }

    @GetMapping("/amount-summary")
    @Operation(summary = "获得商机金额概览（合同/应收/到账统一口径 + 确认报价三层金额）")
    @Parameter(name = "id", description = "商机编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityAmountRespVO> getAmountSummary(
            @RequestParam("id") Long id) {
        return success(priceMasker.maskFor(amountService.opportunitySummary(id), id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得渠道商机分页")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<PageResult<OpportunityRespVO>> getOpportunityPage(@Valid OpportunityPageReqVO pageReqVO) {
        PageResult<OpportunityDO> pageResult = opportunityService.getOpportunityPage(pageReqVO);
        PageResult<OpportunityRespVO> result = BeanUtils.toBean(pageResult, OpportunityRespVO.class);
        // F-04：分页逐行按「这一单」的关系脱敏（兼职人员看同事单只留骨架，read 协作者可看不可改）
        result.getList().forEach(row -> priceMasker.maskFor(row, row.getId()));
        return success(result);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出渠道商机 Excel")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportOpportunityExcel(@Valid OpportunityPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // P2-13：全量导出统一上限，避免一次性把几十万行拉进内存；超出请缩小筛选后分批导
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<OpportunityDO> list = opportunityService.getOpportunityPage(pageReqVO).getList();
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "渠道 / 阶段 / 时间");
        // P2-13：导出前批量预热这一批商机的 relation / 可写位，逐行 maskFor 全部命中缓存（消除 N+1）
        priceMasker.prefetchExport(list.stream().map(OpportunityDO::getId).toList());
        // 导出 Excel：F-04 与分页同口径，逐行按「这一单」的关系脱敏
        ExcelUtils.write(response, "渠道商机.xls", "数据", OpportunityRespVO.class,
                        BeanUtils.toBean(list, OpportunityRespVO.class).stream()
                                .map(row -> priceMasker.maskFor(row, row.getId())).toList());
    }

}
