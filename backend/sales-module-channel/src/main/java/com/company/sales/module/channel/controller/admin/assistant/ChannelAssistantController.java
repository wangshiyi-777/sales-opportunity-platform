package com.company.sales.module.channel.controller.admin.assistant;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAdoptRequirementReqVO;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAdoptSolutionReqVO;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAssistantRespVO;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelMeetingMinutesReqVO;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelMeetingMinutesRespVO;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelSolutionDraftRespVO;
import com.company.sales.module.channel.service.assistant.ChannelAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道业务助手")
@RestController
@RequestMapping("/channel/assistant")
@Validated
public class ChannelAssistantController {

    @Resource
    private ChannelAssistantService channelAssistantService;

    @PostMapping("/follow-up-advice")
    @Operation(summary = "生成商机跟进/催办建议（只读）")
    @Parameter(name = "opportunityId", description = "商机编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelAssistantRespVO> followUpAdvice(@RequestParam("opportunityId") Long opportunityId) {
        return success(channelAssistantService.followUpAdvice(opportunityId));
    }

    @PostMapping("/business-summary")
    @Operation(summary = "生成经营摘要（只读）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelAssistantRespVO> businessSummary() {
        return success(channelAssistantService.businessSummary());
    }

    @PostMapping("/meeting-minutes")
    @Operation(summary = "沟通纪要助手：从沟通记录提取需求/待确认/下一步（只读，草稿需人工采纳）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMeetingMinutesRespVO> meetingMinutes(@Valid @RequestBody ChannelMeetingMinutesReqVO reqVO) {
        return success(channelAssistantService.meetingMinutes(reqVO));
    }

    @PostMapping("/adopt-requirements")
    @Operation(summary = "采纳沟通纪要，生成需求/问题草稿（人工确认后落库）")
    @PreAuthorize("@ss.hasPermission('channel:requirement:create')")
    public CommonResult<List<Long>> adoptRequirements(@Valid @RequestBody ChannelAdoptRequirementReqVO reqVO) {
        return success(channelAssistantService.adoptRequirements(reqVO));
    }

    @PostMapping("/solution-draft")
    @Operation(summary = "方案助手：基于已确认需求生成方案与功能清单草稿（只读，草稿需人工采纳）")
    @Parameter(name = "opportunityId", description = "商机编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelSolutionDraftRespVO> solutionDraft(@RequestParam("opportunityId") Long opportunityId) {
        return success(channelAssistantService.solutionDraft(opportunityId));
    }

    @PostMapping("/adopt-solution")
    @Operation(summary = "采纳方案草稿，生成方案版本草稿（人工确认后落库）")
    @PreAuthorize("@ss.hasPermission('channel:solution-version:create')")
    public CommonResult<Long> adoptSolution(@Valid @RequestBody ChannelAdoptSolutionReqVO reqVO) {
        return success(channelAssistantService.adoptSolution(reqVO));
    }
}
