package com.company.sales.module.channel.controller.admin.partyhealth;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.partyhealth.vo.PartyHealthRespVO;
import com.company.sales.module.channel.service.partyhealth.ChannelPartyHealthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道健康度")
@RestController
@RequestMapping("/channel/party-health")
@Validated
public class ChannelPartyHealthController {

    @Resource
    private ChannelPartyHealthService partyHealthService;

    @GetMapping("/get")
    @Operation(summary = "单个渠道健康度，计算并留存当天快照")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<PartyHealthRespVO> get(@RequestParam("channelPartyId") Long channelPartyId) {
        return success(partyHealthService.get(channelPartyId));
    }

    @GetMapping("/list")
    @Operation(summary = "所有渠道健康度列表（含趋势）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<List<PartyHealthRespVO>> list() {
        return success(partyHealthService.list());
    }
}
