package com.company.sales.module.channel.controller.admin.assistant;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAssistantRespVO;
import com.company.sales.module.channel.service.assistant.ChannelAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
}
