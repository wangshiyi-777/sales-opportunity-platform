package com.company.sales.module.channel.controller.admin.dailybrief;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.dailybrief.vo.DailyBriefRespVO;
import com.company.sales.module.channel.service.dailybrief.ChannelDailyBriefService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 每日一句话简报")
@RestController
@RequestMapping("/channel/daily-brief")
@Validated
public class ChannelDailyBriefController {

    @Resource
    private ChannelDailyBriefService dailyBriefService;

    @GetMapping("/today")
    @Operation(summary = "今天的简报（没有则实时生成）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<DailyBriefRespVO> today() {
        return success(dailyBriefService.today());
    }

    @GetMapping("/list")
    @Operation(summary = "历史简报")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DailyBriefRespVO>> list(@RequestParam(value = "limit", defaultValue = "30") int limit) {
        return success(dailyBriefService.list(limit));
    }
}
