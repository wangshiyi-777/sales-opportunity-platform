package com.company.sales.module.channel.controller.admin.yearsummary;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.yearsummary.vo.YearSummaryRespVO;
import com.company.sales.module.channel.service.yearsummary.ChannelYearSummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 年终总结")
@RestController
@RequestMapping("/channel/year-summary")
@Validated
public class ChannelYearSummaryController {

    @Resource
    private ChannelYearSummaryService yearSummaryService;

    @GetMapping("/get")
    @Operation(summary = "年终总结（签约数/额、回款、新增渠道、追回欠款、风险项）")
    @PreAuthorize("@ss.hasPermission('channel:year-summary:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<YearSummaryRespVO> get(@RequestParam("year") Integer year) {
        return success(yearSummaryService.get(year));
    }
}
