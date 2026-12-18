package com.company.sales.module.channel.controller.admin.annualreview;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.annualreview.vo.AnnualReviewRespVO;
import com.company.sales.module.channel.service.annualreview.ChannelAnnualReviewService;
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

@Tag(name = "管理后台 - 年度合作复盘报告")
@RestController
@RequestMapping("/channel/annual-review")
@Validated
public class ChannelAnnualReviewController {

    @Resource
    private ChannelAnnualReviewService annualReviewService;

    @GetMapping("/report")
    @Operation(summary = "年度合作复盘报告（项目数、合同额、回款、欠款、压价、兑现率、触线次数）")
    @PreAuthorize("@ss.hasPermission('channel:annual-review:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<AnnualReviewRespVO> report(
            @RequestParam("year") Integer year,
            @RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(annualReviewService.report(year, channelPartyId));
    }
}
