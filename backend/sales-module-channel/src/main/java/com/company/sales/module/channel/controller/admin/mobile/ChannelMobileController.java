package com.company.sales.module.channel.controller.admin.mobile;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatRespVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileConfirmReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import com.company.sales.module.channel.service.mobile.ChannelMobileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 移动端业务助手")
@RestController
@RequestMapping("/channel/mobile")
@Validated
public class ChannelMobileController {

    @Resource
    private ChannelMobileService channelMobileService;
    @Resource
    private ChannelMobileQueryService queryService;

    @PostMapping("/chat")
    @Operation(summary = "移动端 AI 对话：查询直接返回；写操作只返回预览，需调用 confirm 确认后执行")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMobileChatRespVO> chat(@Valid @RequestBody ChannelMobileChatReqVO reqVO) {
        return success(channelMobileService.chat(reqVO.getMessage(), reqVO.getOpportunityId()));
    }

    @PostMapping("/confirm")
    @Operation(summary = "移动端：确认或取消 AI 预览的写操作（执行时按正式接口重新校验权限与版本）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMobileChatRespVO> confirm(@Valid @RequestBody ChannelMobileConfirmReqVO reqVO) {
        return success(channelMobileService.confirm(reqVO.getActionId(), reqVO.getAccept()));
    }

    @GetMapping("/home")
    @Operation(summary = "移动端首页：我的待办、今日应跟进商机、我负责的金额汇总")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<Map<String, Object>> home() {
        return success(queryService.home());
    }

    @GetMapping("/opportunities")
    @Operation(summary = "移动端：搜索可见商机")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<List<Map<String, Object>>> opportunities(@RequestParam(value = "keyword", required = false) String keyword,
                                                                 @RequestParam(value = "mine", required = false) Boolean mine,
                                                                 @RequestParam(value = "limit", required = false) Integer limit) {
        return success(queryService.opportunities(keyword, mine, limit));
    }

    @GetMapping("/opportunity")
    @Operation(summary = "移动端：商机详情（金额概览、最近跟进、待办、联系人）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<Map<String, Object>> opportunity(@RequestParam("id") Long id) {
        return success(queryService.opportunity(id));
    }

    @GetMapping("/projects")
    @Operation(summary = "移动端：全部项目进展（含本方合同额、应收、已收、未收）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<List<ChannelMobileProjectVO>> projects() {
        return success(channelMobileService.listProjects());
    }

}
