package com.company.sales.module.channel.controller.admin.bidnotice;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.bidnotice.vo.BidNoticeCreateReqVO;
import com.company.sales.module.channel.controller.admin.bidnotice.vo.BidNoticeRespVO;
import com.company.sales.module.channel.service.bidnotice.ChannelBidNoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 中标公告")
@RestController
@RequestMapping("/channel/bid-notice")
@Validated
public class ChannelBidNoticeController {

    @Resource
    private ChannelBidNoticeService bidNoticeService;

    @GetMapping("/list")
    @Operation(summary = "中标公告列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<BidNoticeRespVO>> list() {
        return success(bidNoticeService.list());
    }

    @PostMapping("/create")
    @Operation(summary = "手工登记中标公告（未开启外网自动检索）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<Long> create(@Valid @RequestBody BidNoticeCreateReqVO request) {
        return success(bidNoticeService.create(request));
    }
}
