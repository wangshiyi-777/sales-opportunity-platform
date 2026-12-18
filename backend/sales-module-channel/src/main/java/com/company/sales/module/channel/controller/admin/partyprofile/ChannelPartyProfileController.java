package com.company.sales.module.channel.controller.admin.partyprofile;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyProfileRespVO;
import com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道画像")
@RestController
@RequestMapping("/channel/party-profile")
@Validated
public class ChannelPartyProfileController {

    @Resource
    private ChannelPartyProfileService profileService;

    @Resource
    private com.company.sales.module.channel.service.partyprofile.ChannelPartyCooperationService cooperationService;

    @GetMapping("/get")
    @Operation(summary = "单个渠道画像：项目数、合同额、平均压价、当前欠款、承诺兑现率")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<PartyProfileRespVO> get(@RequestParam("channelPartyId") Long channelPartyId) {
        return success(profileService.get(channelPartyId));
    }

    @GetMapping("/cooperation-body")
    @Operation(summary = "渠道历史合作体质：合作几单 / 赢单后几天补签 / 开票后几天回款（欠款额仅欠款权限可见）")
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyCooperationBodyVO> body(
            @RequestParam("channelPartyId") Long channelPartyId) {
        return success(cooperationService.body(channelPartyId));
    }

    @GetMapping("/list")
    @Operation(summary = "所有渠道画像列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<List<PartyProfileRespVO>> list() {
        return success(profileService.list());
    }
}
