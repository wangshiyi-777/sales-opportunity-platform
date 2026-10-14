package com.company.sales.module.channel.controller.admin.agent;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatReqVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentConfirmReqVO;
import com.company.sales.module.channel.service.agent.ChannelAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 业务助手（对话驱动）")
@RestController
@RequestMapping("/channel/agent")
@Validated
public class ChannelAgentController {

    @Resource
    private ChannelAgentService agentService;

    @PostMapping("/chat")
    @Operation(summary = "对话：查询直接返回结果卡片；新增/修改只生成待确认卡片")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<AgentChatRespVO> chat(@Valid @RequestBody AgentChatReqVO request) {
        return success(agentService.chat(request));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认（可附带修改后的字段）或取消待确认卡片；执行时重新校验权限、状态与金额")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<Map<String, Object>> confirm(@Valid @RequestBody AgentConfirmReqVO request) {
        return success(agentService.confirm(request.getActionId(), request.getAccept(), request.getFields()));
    }
}
