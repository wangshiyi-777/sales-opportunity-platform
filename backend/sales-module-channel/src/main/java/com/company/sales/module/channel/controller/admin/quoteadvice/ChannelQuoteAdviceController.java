package com.company.sales.module.channel.controller.admin.quoteadvice;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.quoteadvice.vo.QuoteAdviceRespVO;
import com.company.sales.module.channel.service.quoteadvice.ChannelQuoteAdviceService;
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

@Tag(name = "管理后台 - 报价建议")
@RestController
@RequestMapping("/channel/quote-advice")
@Validated
public class ChannelQuoteAdviceController {

    @Resource
    private ChannelQuoteAdviceService quoteAdviceService;

    @GetMapping("/opportunity")
    @Operation(summary = "按同渠道历史压价倒推建议报价")
    @PreAuthorize("@ss.hasPermission('channel:finance:presales')")
    public CommonResult<QuoteAdviceRespVO> opportunity(@RequestParam("opportunityId") Long opportunityId) {
        return success(quoteAdviceService.advice(opportunityId));
    }
}
