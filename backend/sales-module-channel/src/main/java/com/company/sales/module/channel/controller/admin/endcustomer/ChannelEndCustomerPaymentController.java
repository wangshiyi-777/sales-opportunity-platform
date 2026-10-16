package com.company.sales.module.channel.controller.admin.endcustomer;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.endcustomer.vo.EndCustomerPaymentRespVO;
import com.company.sales.module.channel.controller.admin.endcustomer.vo.EndCustomerPaymentSaveReqVO;
import com.company.sales.module.channel.service.endcustomer.ChannelEndCustomerPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 最终客户回款追踪")
@RestController
@RequestMapping("/channel/end-customer-payment")
@Validated
public class ChannelEndCustomerPaymentController {

    @Resource
    private ChannelEndCustomerPaymentService paymentService;

    @GetMapping("/list")
    @Operation(summary = "最终客户回款列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<EndCustomerPaymentRespVO>> list(@RequestParam(value = "opportunityId", required = false) Long opportunityId) {
        return success(paymentService.list(opportunityId));
    }

    @PostMapping("/create")
    @Operation(summary = "登记最终客户回款")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> create(@Valid @RequestBody EndCustomerPaymentSaveReqVO request) {
        return success(paymentService.create(request));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除最终客户回款")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        paymentService.delete(id);
        return success(true);
    }
}
