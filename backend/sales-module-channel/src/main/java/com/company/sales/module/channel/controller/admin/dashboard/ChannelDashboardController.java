package com.company.sales.module.channel.controller.admin.dashboard;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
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

@Tag(name = "管理后台 - 渠道经营看板")
@RestController
@RequestMapping("/channel/dashboard")
@Validated
public class ChannelDashboardController {

    @Resource
    private ChannelDashboardService channelDashboardService;

    @Resource
    private com.company.sales.module.channel.service.dashboard.ChannelDashboardChangeBriefService changeBriefService;

    @GetMapping("/changes")
    @Operation(summary = "工作台近 7 天变化：新签约 / 新到账 / 新逾期 / 新丢单（带逐条明细）")
    @PreAuthorize("@ss.hasPermission('channel:dashboard:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.dashboard.vo.DashboardChangeBriefRespVO> changes() {
        return success(changeBriefService.brief());
    }

    @GetMapping("/summary")
    @Operation(summary = "获得经营看板汇总（商机、金额口径、风险、按渠道汇总）")
    @PreAuthorize("@ss.hasPermission('channel:dashboard:query')")
    public CommonResult<ChannelDashboardRespVO> summary(@RequestParam(value = "ownerUserId", required = false) Long ownerUserId) {
        return success(channelDashboardService.summary(ownerUserId));
    }
}
