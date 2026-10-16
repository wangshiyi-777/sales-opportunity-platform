package com.company.sales.module.channel.controller.admin.paymentterm;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.paymentterm.vo.PaymentTermAnalysisRespVO;
import com.company.sales.module.channel.service.paymentterm.ChannelPaymentTermService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 付款条款对比")
@RestController
@RequestMapping("/channel/payment-term-analysis")
@Validated
public class ChannelPaymentTermController {

    @Resource
    private ChannelPaymentTermService paymentTermService;

    @GetMapping
    @Operation(summary = "付款条款对比（按应收计划期数分桶，统计平均回款天数）")
    @PreAuthorize("@ss.hasPermission('channel:payment-term:query')")
    public CommonResult<List<PaymentTermAnalysisRespVO>> analysis() {
        return success(paymentTermService.analysis());
    }
}
