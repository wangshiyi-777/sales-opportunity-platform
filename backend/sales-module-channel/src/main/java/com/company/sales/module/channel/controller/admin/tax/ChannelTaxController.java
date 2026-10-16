package com.company.sales.module.channel.controller.admin.tax;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConfigRespVO;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConfigSaveReqVO;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConvertRespVO;
import com.company.sales.module.channel.service.tax.ChannelTaxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 含税与不含税口径")
@RestController
@RequestMapping("/channel/tax")
@Validated
public class ChannelTaxController {

    @Resource
    private ChannelTaxService taxService;

    @GetMapping("/config")
    @Operation(summary = "获得税率配置（默认 6%）")
    @PreAuthorize("@ss.hasPermission('channel:tax:query')")
    public CommonResult<TaxConfigRespVO> getConfig() {
        return success(taxService.getConfig());
    }

    @PutMapping("/config")
    @Operation(summary = "修改税率配置")
    @PreAuthorize("@ss.hasPermission('channel:tax:update')")
    public CommonResult<Boolean> updateConfig(@Valid @RequestBody TaxConfigSaveReqVO request) {
        taxService.updateConfig(request);
        return success(true);
    }

    @GetMapping("/convert")
    @Operation(summary = "含税/不含税换算：mode=incl 输入含税价、excl 输入不含税价")
    @Parameter(name = "amount", description = "金额", required = true, example = "106")
    @Parameter(name = "mode", description = "incl 含税、excl 不含税", required = true, example = "incl")
    @PreAuthorize("@ss.hasPermission('channel:tax:query')")
    public CommonResult<TaxConvertRespVO> convert(@RequestParam("amount") BigDecimal amount,
                                                  @RequestParam("mode") String mode) {
        return success(taxService.convert(amount, mode));
    }
}
