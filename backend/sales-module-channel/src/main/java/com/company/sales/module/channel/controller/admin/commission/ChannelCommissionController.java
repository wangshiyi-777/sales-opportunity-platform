package com.company.sales.module.channel.controller.admin.commission;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.commission.vo.CommissionRuleRespVO;
import com.company.sales.module.channel.controller.admin.commission.vo.CommissionRuleSaveReqVO;
import com.company.sales.module.channel.controller.admin.commission.vo.PerformanceSummaryRespVO;
import com.company.sales.module.channel.service.commission.ChannelCommissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 个人业绩与提成")
@RestController
@RequestMapping("/channel")
@Validated
public class ChannelCommissionController {

    @Resource
    private ChannelCommissionService commissionService;

    @GetMapping("/performance/summary")
    @Operation(summary = "个人业绩：回款额、合同额、提成额")
    @PreAuthorize("@ss.hasPermission('channel:performance:query')")
    public CommonResult<List<PerformanceSummaryRespVO>> performanceSummary(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "year", required = false) Integer year) {
        return success(commissionService.performanceSummary(userId, year));
    }

    @GetMapping("/commission-rule/list")
    @Operation(summary = "提成规则列表")
    @PreAuthorize("@ss.hasPermission('channel:commission-rule:query')")
    public CommonResult<List<CommissionRuleRespVO>> listRules() {
        return success(commissionService.listRules());
    }

    @PostMapping("/commission-rule/create")
    @Operation(summary = "新增提成规则")
    @PreAuthorize("@ss.hasPermission('channel:commission-rule:create')")
    public CommonResult<Long> createRule(@Valid @RequestBody CommissionRuleSaveReqVO request) {
        return success(commissionService.createRule(request));
    }

    @PutMapping("/commission-rule/update")
    @Operation(summary = "修改提成规则")
    @PreAuthorize("@ss.hasPermission('channel:commission-rule:update')")
    public CommonResult<Boolean> updateRule(@Valid @RequestBody CommissionRuleSaveReqVO request) {
        commissionService.updateRule(request);
        return success(true);
    }

    @DeleteMapping("/commission-rule/delete")
    @Operation(summary = "删除提成规则")
    @PreAuthorize("@ss.hasPermission('channel:commission-rule:delete')")
    public CommonResult<Boolean> deleteRule(@RequestParam("id") Long id) {
        commissionService.deleteRule(id);
        return success(true);
    }
}
