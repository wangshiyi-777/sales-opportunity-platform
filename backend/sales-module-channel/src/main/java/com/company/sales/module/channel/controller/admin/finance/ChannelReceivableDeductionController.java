package com.company.sales.module.channel.controller.admin.finance;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/channel/receivable-deduction")
public class ChannelReceivableDeductionController {

    @Resource private ChannelReceivableDeductionService deductionService;

    @GetMapping("/list")
    public CommonResult<List<Map<String, Object>>> list(@RequestParam("planId") Long planId) {
        return success(deductionService.list(planId));
    }

    @GetMapping("/pending")
    @io.swagger.v3.oas.annotations.Operation(summary = "总控待审批的平账扣减（手机端待拍板用）")
    public CommonResult<List<Map<String, Object>>> pending() {
        return success(deductionService.pendingApprovals());
    }

    @PostMapping("/apply")
    public CommonResult<Long> apply(@Valid @RequestBody ChannelReceivableDeductionService.ApplyRequest request) {
        return success(deductionService.apply(request));
    }

    @PutMapping("/{action:approve|reject|reverse}")
    public CommonResult<Boolean> decide(@PathVariable("action") String action,
            @Valid @RequestBody ChannelReceivableDeductionService.DecisionRequest request) {
        deductionService.decide(action, request);
        return success(true);
    }
}
