package com.company.sales.module.channel.controller.admin.debt;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionPackRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtAgingRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.StuckDealRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.WriteoffRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.WriteoffSaveReqVO;
import com.company.sales.module.channel.service.debt.ChannelDebtCollectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 电信欠款催收")
@RestController
@RequestMapping("/channel/debt")
@Validated
public class ChannelDebtCollectionController {

    @Resource
    private ChannelDebtCollectionService collectionService;

    // ============================== 5. 卡了多久 ==============================

    @GetMapping("/stuck-deals")
    @Operation(summary = "卡住的项目：赢单未签、签了未收，按停留天数排序")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<StuckDealRespVO>> stuckDeals(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(collectionService.stuckDeals(channelPartyId));
    }

    // ============================== 11. 欠款账龄 ==============================

    @GetMapping("/aging")
    @Operation(summary = "欠款账龄：按欠款产生日所在年份/季度分组")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtAgingRespVO>> aging(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(collectionService.aging(channelPartyId));
    }

    // ============================== 29. 催款日志 ==============================

    @GetMapping("/collection-log/list")
    @Operation(summary = "催款日志列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<CollectionLogRespVO>> logs(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                                        @RequestParam(value = "opportunityId", required = false) Long opportunityId,
                                                        @RequestParam(value = "limit", defaultValue = "50") int limit) {
        return success(collectionService.logs(channelPartyId, opportunityId, limit));
    }

    @PostMapping("/collection-log/create")
    @Operation(summary = "登记催款日志（对象、结果、下一步）")
    @PreAuthorize("@ss.hasPermission('channel:debt:collection-log')")
    public CommonResult<Long> createLog(@Valid @RequestBody CollectionLogSaveReqVO request) {
        return success(collectionService.createLog(request));
    }

    @DeleteMapping("/collection-log/delete")
    @Operation(summary = "删除催款日志")
    @PreAuthorize("@ss.hasPermission('channel:debt:collection-log')")
    public CommonResult<Boolean> deleteLog(@RequestParam("id") Long id) {
        collectionService.deleteLog(id);
        return success(true);
    }

    // ============================== 31. 坏账核销 ==============================

    @GetMapping("/writeoff/list")
    @Operation(summary = "坏账核销记录（单独统计，不计入还款）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<WriteoffRespVO>> writeoffs() {
        return success(collectionService.writeoffs());
    }

    @PostMapping("/writeoff/create")
    @Operation(summary = "登记坏账核销")
    @PreAuthorize("@ss.hasPermission('channel:debt:writeoff')")
    public CommonResult<Long> createWriteoff(@Valid @RequestBody WriteoffSaveReqVO request) {
        return success(collectionService.createWriteoff(request));
    }

    @DeleteMapping("/writeoff/delete")
    @Operation(summary = "删除坏账核销记录")
    @PreAuthorize("@ss.hasPermission('channel:debt:writeoff')")
    public CommonResult<Boolean> deleteWriteoff(@RequestParam("id") Long id) {
        collectionService.deleteWriteoff(id);
        return success(true);
    }

    // ============================== 27. 催款材料包 ==============================

    @GetMapping("/collection-pack")
    @Operation(summary = "催款材料包：对账单、账龄、催款日志、谈话要点与文字版聚合")
    @PreAuthorize("@ss.hasPermission('channel:debt:collection-pack')")
    public CommonResult<CollectionPackRespVO> collectionPack(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(collectionService.collectionPack(channelPartyId));
    }
}
