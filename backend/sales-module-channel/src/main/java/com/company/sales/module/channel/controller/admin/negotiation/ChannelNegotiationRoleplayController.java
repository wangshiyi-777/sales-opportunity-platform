package com.company.sales.module.channel.controller.admin.negotiation;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationReplyReqVO;
import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationReplyRespVO;
import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationStartRespVO;
import com.company.sales.module.channel.service.negotiation.ChannelNegotiationRoleplayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 谈判陪练")
@RestController
@RequestMapping("/channel/negotiation-roleplay")
@Validated
public class ChannelNegotiationRoleplayController {

    @Resource
    private ChannelNegotiationRoleplayService negotiationRoleplayService;

    @PostMapping("/start")
    @Operation(summary = "按渠道画像生成角色设定与开场白")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<NegotiationStartRespVO> start(@RequestParam("channelPartyId") Long channelPartyId) {
        return success(negotiationRoleplayService.start(channelPartyId));
    }

    @PostMapping("/reply")
    @Operation(summary = "输入我方话术，返回规则化策略提示")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<NegotiationReplyRespVO> reply(@Valid @RequestBody NegotiationReplyReqVO request) {
        return success(negotiationRoleplayService.reply(request));
    }
}
