package com.company.sales.module.channel.controller.admin.monthlyreview;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.monthlyreview.vo.MonthlyReviewRespVO;
import com.company.sales.module.channel.service.monthlyreview.ChannelMonthlyReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 月度复盘")
@RestController
@RequestMapping("/channel/monthly-review")
@Validated
public class ChannelMonthlyReviewController {

    @Resource
    private ChannelMonthlyReviewService monthlyReviewService;

    @GetMapping("/get")
    @Operation(summary = "查看月度复盘（已保存返回快照，否则实时计算）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<MonthlyReviewRespVO> get(@RequestParam("month") String month) {
        return success(monthlyReviewService.get(month));
    }

    @PostMapping("/generate")
    @Operation(summary = "生成并保存月度复盘")
    @PreAuthorize("@ss.hasPermission('channel:debt:create') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<MonthlyReviewRespVO> generate(@RequestParam("month") String month) {
        return success(monthlyReviewService.generate(month));
    }
}
