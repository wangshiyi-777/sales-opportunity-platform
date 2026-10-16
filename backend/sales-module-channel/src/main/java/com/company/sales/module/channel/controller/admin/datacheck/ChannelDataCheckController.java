package com.company.sales.module.channel.controller.admin.datacheck;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.datacheck.vo.DataCheckSummaryRespVO;
import com.company.sales.module.channel.service.datacheck.ChannelDataCheckService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 数据自检")
@RestController
@RequestMapping("/channel/data-check")
@Validated
public class ChannelDataCheckController {

    @Resource
    private ChannelDataCheckService dataCheckService;

    @GetMapping("/summary")
    @Operation(summary = "数据自检摘要：商机/合同/到账/承诺数量，以及缺价格等需补录项")
    @PreAuthorize("@ss.hasPermission('channel:data-check:query')")
    public CommonResult<DataCheckSummaryRespVO> summary() {
        return success(dataCheckService.summary());
    }
}
