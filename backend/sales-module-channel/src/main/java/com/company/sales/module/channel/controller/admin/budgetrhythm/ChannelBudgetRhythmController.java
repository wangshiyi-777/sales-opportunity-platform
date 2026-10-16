package com.company.sales.module.channel.controller.admin.budgetrhythm;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.budgetrhythm.vo.BudgetRhythmRespVO;
import com.company.sales.module.channel.service.budgetrhythm.ChannelBudgetRhythmService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 客户预算节奏")
@RestController
@RequestMapping("/channel/budget-rhythm")
@Validated
public class ChannelBudgetRhythmController {

    @Resource
    private ChannelBudgetRhythmService budgetRhythmService;

    @GetMapping
    @Operation(summary = "客户预算节奏（按最终客户的签约、付款月份，12 个月桶）")
    @PreAuthorize("@ss.hasPermission('channel:budget-rhythm:query')")
    public CommonResult<List<BudgetRhythmRespVO>> rhythm(
            @RequestParam(value = "partyId", required = false) Long partyId,
            @RequestParam(value = "customerName", required = false) String customerName) {
        return success(budgetRhythmService.rhythm(partyId, customerName));
    }
}
