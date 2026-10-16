package com.company.sales.module.channel.controller.admin.bidcalendar;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.bidcalendar.vo.BidCalendarEventRespVO;
import com.company.sales.module.channel.service.bidcalendar.ChannelBidCalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 招投标日历")
@RestController
@RequestMapping("/channel/bid-calendar")
@Validated
public class ChannelBidCalendarController {

    @Resource
    private ChannelBidCalendarService bidCalendarService;

    @GetMapping
    @Operation(summary = "招投标日历：聚合预计签约、应收到期、承诺到期、合同签署节点")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<BidCalendarEventRespVO>> events(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return success(bidCalendarService.events(from, to));
    }
}
