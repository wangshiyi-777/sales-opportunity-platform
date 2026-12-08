package com.company.sales.module.channel.controller.admin.kpi;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.kpi.vo.ChannelWeeklyReportRespVO;
import com.company.sales.module.channel.service.kpi.ChannelKpiSnapshotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 老板周报")
@RestController
@RequestMapping("/channel/kpi")
@Validated
public class ChannelKpiController {

    @Resource
    private ChannelKpiSnapshotService kpiService;

    @GetMapping("/weekly")
    @Operation(summary = "本周周报：四个问题 + 环比 + 本周回款/还款/新签 + 风险")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<ChannelWeeklyReportRespVO> weekly() {
        return success(kpiService.weekly());
    }

    @GetMapping("/channel-contrib")
    @Operation(summary = "复盘：各渠道本月 / 上月到账（渠道贡献前五）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<java.util.Map<String, Object>>> channelContrib(
            @RequestParam(value = "month", required = false) String month) {
        return success(kpiService.channelContrib(month));
    }

    @GetMapping("/history")
    @Operation(summary = "周报历史")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<ChannelWeeklyReportRespVO>> history(@RequestParam(value = "limit", defaultValue = "12") int limit) {
        return success(kpiService.history(limit));
    }
}
