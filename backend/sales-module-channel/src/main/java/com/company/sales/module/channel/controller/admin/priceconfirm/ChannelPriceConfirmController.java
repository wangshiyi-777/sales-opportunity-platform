package com.company.sales.module.channel.controller.admin.priceconfirm;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.priceconfirm.vo.PriceConfirmConfirmReqVO;
import com.company.sales.module.channel.service.priceconfirm.ChannelPriceConfirmService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 约定价确认函")
@RestController
@RequestMapping("/channel/price-confirm")
@Validated
public class ChannelPriceConfirmController {

    @Resource
    private ChannelPriceConfirmService priceConfirmService;

    @GetMapping("/letter")
    @Operation(summary = "生成约定价确认函文本")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<String> letter(@RequestParam("opportunityId") Long opportunityId) {
        return success(priceConfirmService.letter(opportunityId));
    }

    @PostMapping("/confirm")
    @Operation(summary = "保存对方确认的约定价确认函为价格凭证")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> confirm(@Valid @RequestBody PriceConfirmConfirmReqVO request) {
        return success(priceConfirmService.confirm(request));
    }
}
